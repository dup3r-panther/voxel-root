



use std::io::{self, Read, Write};
use std::net::Shutdown;
use std::os::unix::fs::PermissionsExt;
use std::os::unix::io::FromRawFd;
use std::os::unix::net::{UnixListener, UnixStream};
use std::os::unix::process::CommandExt;
use std::process::{Command, Stdio};

use crate::install::{StageFailure, StageSetup};

pub fn socket_path(base: &str) -> String {
    format!("{}/sud.sock", base.trim_end_matches('/'))
}



pub const ABSTRACT_NAME: &str = "tiramisu_sud";

const AF_UNIX: i32 = 1;
const SOCK_STREAM: i32 = 1;

#[repr(C)]
struct RawSockaddrUn {
    family: u16,
    path: [u8; 108],
}

unsafe extern "C" {
    fn socket(domain: i32, ty: i32, protocol: i32) -> i32;
    fn bind(fd: i32, addr: *const RawSockaddrUn, len: u32) -> i32;
    fn connect(fd: i32, addr: *const RawSockaddrUn, len: u32) -> i32;
    fn listen(fd: i32, backlog: i32) -> i32;
    fn close(fd: i32) -> i32;
}

fn abstract_addr() -> RawSockaddrUn {
    let mut a = RawSockaddrUn { family: AF_UNIX as u16, path: [0u8; 108] };
    
    
    a.path[1..1 + ABSTRACT_NAME.len()].copy_from_slice(ABSTRACT_NAME.as_bytes());
    a
}

const ABSTRACT_LEN: u32 = 2 + 1 + ABSTRACT_NAME.len() as u32;

fn bind_abstract() -> std::io::Result<UnixListener> {
    unsafe {
        let fd = socket(AF_UNIX, SOCK_STREAM, 0);
        if fd < 0 {
            return Err(std::io::Error::last_os_error());
        }
        let addr = abstract_addr();
        if bind(fd, &addr, ABSTRACT_LEN) < 0 {
            let e = std::io::Error::last_os_error();
            let _ = close(fd);
            return Err(e);
        }
        if listen(fd, 16) < 0 {
            let e = std::io::Error::last_os_error();
            let _ = close(fd);
            return Err(e);
        }
        Ok(UnixListener::from_raw_fd(fd))
    }
}

fn connect_abstract() -> std::io::Result<UnixStream> {
    unsafe {
        let fd = socket(AF_UNIX, SOCK_STREAM, 0);
        if fd < 0 {
            return Err(std::io::Error::last_os_error());
        }
        let addr = abstract_addr();
        if connect(fd, &addr, ABSTRACT_LEN) < 0 {
            let e = std::io::Error::last_os_error();
            let _ = close(fd);
            return Err(e);
        }
        Ok(UnixStream::from_raw_fd(fd))
    }
}

fn sh_args(args: &[String]) -> Command {
    let mut cmd = Command::new("/system/bin/sh");
    if args.is_empty() {
        cmd.arg("-i");
    } else if args[0] == "-c" {
        cmd.arg("-c")
            .arg(args.iter().skip(1).cloned().collect::<Vec<_>>().join(" "));
    } else {
        cmd.args(args);
    }
    cmd
}



pub fn daemon(base: &str) {
    let sock = socket_path(base);
    let abstract_listener = match bind_abstract() {
        Ok(l) => l,
        Err(_) => return,
    };
    let fs_listener = {
        let _ = std::fs::remove_file(&sock);
        UnixListener::bind(&sock).ok().map(|l| {
            
            let _ = std::fs::set_permissions(&sock, std::fs::Permissions::from_mode(0o666));
            
            let _ = Command::new("/system/bin/chcon")
                .arg("u:object_r:shell_data_file:s0")
                .arg(&sock)
                .status();
            l
        })
    };
    if let Some(l) = fs_listener {
        std::thread::spawn(move || serve(l));
    }
    serve(abstract_listener);
}

fn serve(listener: UnixListener) {
    let mut children: Vec<std::process::Child> = Vec::new();
    for stream in listener.incoming() {
        
        children.retain_mut(|c| c.try_wait().ok().flatten().is_none());

        let mut stream = match stream {
            Ok(s) => s,
            Err(_) => continue,
        };
        
        let mut buf = Vec::new();
        let mut byte = [0u8; 1];
        loop {
            match stream.read(&mut byte) {
                Ok(0) | Err(_) => break,
                Ok(_) => {
                    if byte[0] == b'\n' {
                        break;
                    }
                    buf.push(byte[0]);
                }
            }
        }
        let args: Vec<String> = String::from_utf8_lossy(&buf)
            .split('\u{0}')
            .filter(|s| !s.is_empty())
            .map(|s| s.to_string())
            .collect();

        let a = match stream.try_clone() {
            Ok(s) => s,
            Err(_) => continue,
        };
        let b = match stream.try_clone() {
            Ok(s) => s,
            Err(_) => continue,
        };
        let mut cmd = sh_args(&args);
        cmd.stdin(Stdio::from(std::os::fd::OwnedFd::from(a)))
            .stdout(Stdio::from(std::os::fd::OwnedFd::from(b)))
            .stderr(Stdio::from(std::os::fd::OwnedFd::from(stream)));
        if let Ok(child) = cmd.spawn() {
            children.push(child);
        }
    }
}



pub fn client(base: &str, args: &[String]) -> ! {
    let sock = socket_path(base);
    
    
    let mut stream = match connect_abstract() {
        Ok(s) => s,
        Err(_) => match UnixStream::connect(&sock) {
            Ok(s) => s,
            Err(e) => {
                eprintln!("su: daemon not reachable: {e}");
                std::process::exit(1);
            }
        },
    };
    let mut line = args.join("\u{0}");
    line.push('\n');
    if stream.write_all(line.as_bytes()).is_err() {
        std::process::exit(1);
    }

    let mut inbound = match stream.try_clone() {
        Ok(s) => s,
        Err(_) => std::process::exit(1),
    };
    let mut outbound = stream;
    let mut stdin = io::stdin();
    let mut stdout = io::stdout();
    let up = std::thread::spawn(move || {
        let _ = io::copy(&mut stdin, &mut outbound);
        let _ = outbound.shutdown(Shutdown::Write);
    });
    let _ = io::copy(&mut inbound, &mut stdout);
    let _ = up.join();
    std::process::exit(0);
}


pub fn install_fallback(
    io: &mut dyn crate::install::DeviceOps,
    setup: &StageSetup,
    events: &mut Vec<String>,
) -> Result<(), StageFailure> {
    let self_exe = std::env::current_exe().map_err(|e| StageFailure::SuUnavailable {
        details: format!("current_exe: {e}"),
    })?;

    let mut cmd = Command::new(&self_exe);
    cmd.arg("sud")
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::null());
    unsafe {
        cmd.pre_exec(|| {
            extern "C" {
                fn setsid() -> i32;
            }
            let _ = setsid();
            Ok(())
        });
    }
    cmd.spawn().map_err(|e| StageFailure::SuUnavailable {
        details: format!("spawn sud: {e}"),
    })?;

    let sock = socket_path(&setup.base_dir);
    let mut up = false;
    for _ in 0..40 {
        if io.path_exists(&sock) {
            up = true;
            break;
        }
        io.sleep_ms(250);
    }
    if !up {
        return Err(StageFailure::SuUnavailable {
            details: "sud socket never appeared".to_string(),
        });
    }

    let su_path = "/data/local/tmp/su";
    let _ = std::fs::remove_file(su_path);
    if std::fs::hard_link(&self_exe, su_path).is_err() {
        std::fs::copy(&self_exe, su_path).map_err(|e| StageFailure::SuUnavailable {
            details: format!("install su client: {e}"),
        })?;
    }
    let _ = std::fs::set_permissions(su_path, std::fs::Permissions::from_mode(0o755));

    let res = io.run(su_path, &["-c", "id"]).map_err(|e| {
        StageFailure::SuUnavailable {
            details: e,
        }
    })?;
    let reply = format!("{}{}", res.stdout, res.stderr);
    if res.code != 0 || !reply.contains("uid=0") {
        return Err(StageFailure::SuUnavailable { details: reply });
    }

    events.push("[+] userspace su active at /data/local/tmp/su".to_string());
    Ok(())
}
