


mod check;
mod install;
mod lkm;
mod su;

use std::fs;
use std::io::{self, Write};
use std::path::Path;
use std::process::Command;
use std::thread;
use std::time::Duration;

use install::{DeviceOps, StageSetup, install_sukisu_nova};

const DEFAULT_STAGE_DIR: &str = "/data/local/tmp/.tiramisu";
const DEFAULT_KMI: &str = "android12-5.10";

struct RealDevice;

impl DeviceOps for RealDevice {
    fn euid(&self) -> u32 {
        if let Ok(status) = fs::read_to_string("/proc/self/status") {
            for line in status.lines() {
                if let Some(rest) = line.strip_prefix("Uid:") {
                    if let Some(field) = rest.split_whitespace().nth(1) {
                        if let Ok(v) = field.parse::<u32>() {
                            return v;
                        }
                    }
                }
            }
        }
        u32::MAX
    }

    fn path_exists(&self, path: &str) -> bool {
        Path::new(path).exists()
    }

    fn read_text(&self, path: &str) -> Option<String> {
        fs::read_to_string(path).ok()
    }

    fn run(
        &mut self,
        program: &str,
        args: &[&str],
    ) -> Result<install::ChildOutput, String> {
        let out = Command::new(program)
            .args(args)
            .output()
            .map_err(|e| format!("spawn {program}: {e}"))?;
        Ok(install::ChildOutput {
            code: out.status.code().unwrap_or(-1),
            stdout: String::from_utf8_lossy(&out.stdout).into_owned(),
            stderr: String::from_utf8_lossy(&out.stderr).into_owned(),
        })
    }

    fn load_module(&mut self, path: &str, params: &str) -> Result<(), String> {
        lkm::load_module_510(path, params).map_err(|e| e.0)
    }

    fn sleep_ms(&mut self, ms: u64) {
        thread::sleep(Duration::from_millis(ms));
    }
}


fn emit(line: &str) {
    {
        let mut out = io::stdout().lock();
        let _ = writeln!(out, "{line}");
        let _ = out.flush();
    }
    let _ = Command::new("/system/bin/sync").status();
}


fn dump_pstore(dir: &str) {
    use std::os::unix::fs::PermissionsExt;
    let mut blob = String::new();
    if let Ok(entries) = fs::read_dir("/sys/fs/pstore") {
        for entry in entries.flatten() {
            let path = entry.path();
            let Ok(meta) = entry.metadata() else {
                continue;
            };
            if !meta.is_file() || meta.len() > 4 * 1024 * 1024 {
                continue;
            }
            if let Ok(bytes) = fs::read(&path) {
                let name = entry.file_name().to_string_lossy().into_owned();
                blob.push_str(&format!(
                    "===== {name} ({} bytes) =====\n",
                    bytes.len()
                ));
                blob.push_str(&String::from_utf8_lossy(&bytes));
                blob.push('\n');
            }
        }
    }
    if blob.is_empty() {
        return;
    }
    let path = format!("{}/pstore_capture.txt", dir.trim_end_matches('/'));
    if fs::write(&path, blob).is_ok() {
        let _ = fs::set_permissions(&path, fs::Permissions::from_mode(0o644));
    }
}

fn main() {
    let base = std::env::var("TIRAMISU_STAGE_DIR")
        .unwrap_or_else(|_| DEFAULT_STAGE_DIR.to_string());


    let argv: Vec<String> = std::env::args().collect();
    let exe = argv.first().cloned().unwrap_or_default();
    if argv.get(1).map(|a| a == "sud").unwrap_or(false) {
        su::daemon(&base);
        return;
    }
    if argv.get(1).map(|a| a == "suclient").unwrap_or(false) {
        su::client(&base, &argv[2..].to_vec());
    }
    if exe.ends_with("/su") || exe == "su" {
        su::client(&base, &argv[1..].to_vec());
    }

    let kmi = std::env::var("TIRAMISU_KMI").unwrap_or_else(|_| DEFAULT_KMI.to_string());
    let mut setup = StageSetup::new(kmi);
    setup.base_dir = base;
    let mut dev = RealDevice;

    dump_pstore(&setup.base_dir);
    emit("[.] tiramisu root stage starting (SukiSU Nova)");
    match install_sukisu_nova(&mut dev, &setup) {
        Ok(report) => {
            emit(&format!(
                "[+] tiramisu stage complete: module_load_skipped={} manager_install_ok={} su_uid={}",
                report.module_load_skipped, report.manager_install_ok, report.su_uid
            ));
            for m in &report.evidence {
                emit(m);
            }
            emit(
                "[helper] SukiSU Nova active; /system/bin/su answers uid 0 \
                 (stock sh untouched, /odm/bin untouched)",
            );
            if report.zygisk_soft_reboot {
                emit("[.] NyaZygisk needs a fresh zygote - soft rebooting via ksud");
                thread::sleep(Duration::from_secs(2));
                let ksud = setup.daemon_bin();
                let _ = Command::new(&ksud).args(["zygisk", "on"]).status();
                let _ = Command::new(&ksud).args(["soft-reboot"]).status();
            }
        }
        Err(err) => {
            emit(&format!("[-] tiramisu root stage failed: {err}"));
            emit("SU_DOWN");
            std::process::exit(1);
        }
    }
}
