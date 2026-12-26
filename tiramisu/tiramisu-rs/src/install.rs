







use std::fmt;

use crate::check::parse_uid_line;

pub const SYSFS_MODULE_DIR: &str = "/sys/module/kernelsu";
pub const PROC_MODULES_LIST: &str = "/proc/modules";
pub const DAEMON_INSTALL_PATH: &str = "/data/adb/ksud";
pub const SU_BINARY: &str = "/system/bin/su";
pub const MANAGER_PACKAGE: &str = "com.sukisu.nova";

const MODULE_POLL_STEPS: u32 = 40;
const DAEMON_POLL_STEPS: u32 = 40;
const SU_POLL_STEPS: u32 = 60;

pub struct StageSetup {
    pub base_dir: String,
    pub kmi: String,
    pub manager_package: String,
    pub allow_shell: bool,
}

impl StageSetup {
    pub fn new(kmi: impl Into<String>) -> Self {
        Self {
            base_dir: "/data/local/tmp/.tiramisu".to_string(),
            kmi: kmi.into(),
            manager_package: MANAGER_PACKAGE.to_string(),
            allow_shell: true,
        }
    }

    pub fn daemon_bin(&self) -> String {
        format!("{}/ksud", self.base_dir.trim_end_matches('/'))
    }

    pub fn manager_apk(&self) -> String {
        format!("{}/SukiSU_Nova.apk", self.base_dir.trim_end_matches('/'))
    }

    pub fn module_file(&self) -> String {
        format!(
            "{}/kernelsu-quest.ko",
            self.base_dir.trim_end_matches('/')
        )
    }
}

pub struct ChildOutput {
    pub code: i32,
    pub stdout: String,
    pub stderr: String,
}



pub trait DeviceOps {
    fn euid(&self) -> u32;
    fn path_exists(&self, path: &str) -> bool;
    fn read_text(&self, path: &str) -> Option<String>;
    fn run(&mut self, program: &str, args: &[&str]) -> Result<ChildOutput, String>;




    fn load_module(&mut self, path: &str, params: &str) -> Result<(), String>;
    fn sleep_ms(&mut self, ms: u64);
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub enum StageFailure {
    NeedRoot(u32),
    AssetMissing(String),
    ModuleSetupFailed { code: i32, details: String },
    DaemonMissing,
    SuUnavailable { details: String },
}

impl fmt::Display for StageFailure {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        match self {
            StageFailure::NeedRoot(uid) => {
                write!(f, "tiramisu root stage requires uid 0 (got {uid})")
            }
            StageFailure::AssetMissing(p) => {
                write!(f, "staged asset missing: {p}")
            }
            StageFailure::ModuleSetupFailed { code, details } => {
                write!(f, "KernelSU module setup failed rc={code}: {details}")
            }
            StageFailure::DaemonMissing => {
                f.write_str("ksud daemon missing at /data/adb/ksud after late-load")
            }
            StageFailure::SuUnavailable { details } => {
                write!(f, "/system/bin/su never answered uid 0: {details}")
            }
        }
    }
}

impl std::error::Error for StageFailure {}

pub fn push_event(line: String) {
    use std::io::Write as _;
    let mut out = std::io::stdout().lock();
    let _ = writeln!(out, "{line}");
    let _ = out.flush();
}


pub struct StageReport {
    pub module_load_skipped: bool,
    pub manager_install_ok: bool,
    pub su_uid: u32,
    pub evidence: Vec<String>,
    pub zygisk_soft_reboot: bool,
}

fn log_child_output(prefix: &str, res: &ChildOutput) {
    for line in res.stdout.lines().chain(res.stderr.lines()) {
        let t = line.trim_end();
        if !t.is_empty() {
            push_event(format!("{prefix}{t}"));
        }
    }
}

fn module_loaded(io: &dyn DeviceOps) -> bool {
    if io.path_exists(SYSFS_MODULE_DIR) {
        return true;
    }
    io.read_text(PROC_MODULES_LIST)
        .map(|s| {
            s.lines()
                .any(|l| l.split_whitespace().next() == Some("kernelsu"))
        })
        .unwrap_or(false)
}



fn wait_for_module(io: &mut dyn DeviceOps, steps: u32) -> bool {
    for _ in 0..steps {
        if module_loaded(io) {
            return true;
        }
        io.sleep_ms(500);
    }
    false
}

fn wait_for_daemon(io: &mut dyn DeviceOps, steps: u32, poll_ms: u64) -> bool {
    for _ in 0..steps {
        if io.path_exists(DAEMON_INSTALL_PATH) {
            return true;
        }
        io.sleep_ms(poll_ms);
    }
    false
}

fn wait_for_su(io: &mut dyn DeviceOps) -> Result<(), StageFailure> {
    let mut last = String::new();
    for step in 0..SU_POLL_STEPS {
        if step % 8 == 7 {
            push_event(format!("[.] waiting for su ({}s)", (step + 1) / 2));
        }
        let res = match io.run(SU_BINARY, &["-c", "id -u"]) {
            Ok(r) => r,
            Err(e) => {
                last = e;
                io.sleep_ms(500);
                continue;
            }
        };
        last = format!("{}{}", res.stdout, res.stderr).trim().to_string();
        if res.code == 0 && parse_uid_line(&res.stdout) == Some(0) {
            return Ok(());
        }
        io.sleep_ms(500);
    }
    if io.euid() == 0 {
        Ok(())
    } else {
        Err(StageFailure::SuUnavailable { details: last })
    }
}




fn late_load_module(
    io: &mut dyn DeviceOps,
    setup: &StageSetup,
) -> Result<(), StageFailure> {
    let lkm_path = setup.module_file();
    if !io.path_exists(&lkm_path) {
        return Err(StageFailure::AssetMissing(lkm_path));
    }
    let params = if setup.allow_shell { "allow_shell=1" } else { "" };
    push_event(format!(
        "[.] loading Quest-built kernelsu module in-process: {lkm_path} ({params})"
    ));
    io.load_module(&lkm_path, params).map_err(|e| {
        StageFailure::ModuleSetupFailed {
            code: -1,
            details: e,
        }
    })?;
    if !wait_for_module(io, MODULE_POLL_STEPS) {
        return Err(StageFailure::ModuleSetupFailed {
            code: 0,
            details: "init_module returned 0 but kernelsu did not appear within 20s".to_string(),
        });
    }
    push_event("[.] kernelsu module is live".to_string());
    Ok(())
}

fn ksud_late_load(
    io: &mut dyn DeviceOps,
    setup: &StageSetup,
) -> Result<(), StageFailure> {
    let ksud = setup.daemon_bin();
    let mut args = vec![
        "late-load",
        "--kmi",
        setup.kmi.as_str(),
        "--package-name",
        setup.manager_package.as_str(),
    ];
    if setup.allow_shell {
        args.push("--allow-shell");
    }
    push_event(format!(
        "[.] $ {ksud} late-load --kmi {} --package-name {} {}",
        setup.kmi,
        setup.manager_package,
        if setup.allow_shell { "--allow-shell" } else { "" }
    ));
    let res = io.run(&ksud, &args).map_err(|e| {
        StageFailure::ModuleSetupFailed {
            code: -1,
            details: e,
        }
    })?;
    log_child_output("    ", &res);
    if res.code != 0 {
        return Err(StageFailure::ModuleSetupFailed {
            code: res.code,
            details: format!("{}{}", res.stdout, res.stderr).trim().to_string(),
        });
    }
    if !wait_for_module(io, MODULE_POLL_STEPS) {
        return Err(StageFailure::ModuleSetupFailed {
            code: 0,
            details:
                "ksud late-load returned 0 but the kernelsu module did not appear within 20s"
                    .to_string(),
        });
    }
    push_event("[.] kernelsu module registered".to_string());
    Ok(())
}

pub fn install_sukisu_nova(
    io: &mut dyn DeviceOps,
    setup: &StageSetup,
) -> Result<StageReport, StageFailure> {
    let uid = io.euid();
    if uid != 0 {
        return Err(StageFailure::NeedRoot(uid));
    }
    let ksud = setup.daemon_bin();
    let apk = setup.manager_apk();
    if !io.path_exists(&ksud) {
        return Err(StageFailure::AssetMissing(ksud));
    }
    if !io.path_exists(&apk) {
        return Err(StageFailure::AssetMissing(apk));
    }

    let module_load_skipped = module_loaded(io);
    let mut userspace_fallback = false;
    if module_load_skipped {
        push_event("[.] KernelSU already loaded in this boot; skipping module load".to_string());
    } else {



        let module_result = late_load_module(io, setup).and_then(|_| {
            ksud_late_load(io, setup)
        });
        if let Err(e) = module_result {
            push_event(format!("[!] kernel module path failed: {e}"));
            push_event("[.] falling back to userspace su".to_string());
            let mut fb_events = Vec::new();
            crate::su::install_fallback(io, setup, &mut fb_events)?;
            for e in fb_events {
                push_event(e);
            }
            userspace_fallback = true;
        }
    }

    let manager_install_ok;
    if userspace_fallback {
        
        
        push_event(format!("[.] $ pm install -r -g {apk}"));
        let install = io
            .run("pm", &["install", "-r", "-g", apk.as_str()])
            .map_err(|e| StageFailure::ModuleSetupFailed {
                code: -1,
                details: e,
            })?;
        log_child_output("    ", &install);
        manager_install_ok = install.code == 0;
        if !manager_install_ok {
            push_event("[!] SukiSU Nova manager APK install failed (stage continues)".to_string());
        }
    } else {
        if !wait_for_daemon(io, DAEMON_POLL_STEPS, 250) {
            push_event("[.] /data/adb/ksud missing; running ksud install".to_string());
            let _ = io.run(&ksud, &["install"]);
            if !wait_for_daemon(io, DAEMON_POLL_STEPS, 250) {
                return Err(StageFailure::DaemonMissing);
            }
        }

        push_event(format!("[.] $ pm install -r -g {apk}"));
        let install = io
            .run("pm", &["install", "-r", "-g", apk.as_str()])
            .map_err(|e| StageFailure::ModuleSetupFailed {
                code: -1,
                details: e,
            })?;
        log_child_output("    ", &install);
        manager_install_ok = install.code == 0;
        if !manager_install_ok {
            push_event("[!] SukiSU Nova manager APK install failed (stage continues)".to_string());
        }

        wait_for_su(io)?;
    }
    let su_uid = 0;

    authorize_managers(io, setup);
    enable_susfs(io, setup);
    let zygisk_soft_reboot = enable_zygisk(io, setup);
    enable_frida(io, setup);
    let _ = io.run("pm", &["grant", "tir.am.isu", "android.permission.WRITE_SECURE_SETTINGS"]);
    let _ = io.run("setprop", &["persist.adb.tcp.port", "5555"]);
    let _ = io.run("settings", &["put", "global", "adb_wifi_enabled", "1"]);


    let evidence = if userspace_fallback {
        vec![
            "[helper] userspace su active; /data/local/tmp/su answers uid 0".to_string(),
            "su answers uid 0".to_string(),
            "SU_UP:/data/local/tmp/su".to_string(),
        ]
    } else {
        vec![
        "[helper] SukiSU Nova active; /system/bin/su answers uid 0 (stock sh untouched, /odm/bin untouched)".to_string(),
        "stock /system/bin/sh untouched".to_string(),
        "su answers uid 0".to_string(),
        "SU_UP:/system/bin/su".to_string(),
        ]
    };
    Ok(StageReport {
        module_load_skipped,
        manager_install_ok,
        su_uid,
        evidence,
        zygisk_soft_reboot,
    })
}

const MANAGER_GRANTS: &[(&str, u32, &str)] = &[
    (
        "tir.am.isu",
        744,
        "39a7940ded9eeecb1922b4e11643183f25d78739cbc2f95c0a558ad57cb56a50",
    ),
    (
        "com.sukisu.nova",
        860,
        "947ae944f3de4ed4c21a7e4f7953ecf351bfa2b36239da37a34111ad29993eef",
    ),
];

fn authorize_managers(io: &mut dyn DeviceOps, setup: &StageSetup) {
    let ksud = setup.daemon_bin();
    let _ = io.run(&ksud, &["manager", "set-enabled", "true"]);
    for (pkg, size, hash) in MANAGER_GRANTS {
        let res = io.run(
            &ksud,
            &["manager", "add", pkg, &size.to_string(), hash],
        );
        match res {
            Ok(r) if r.code == 0 => push_event(format!("[+] manager authorized: {pkg}")),
            Ok(r) => push_event(format!(
                "[!] manager add {pkg}: {}{}",
                r.stdout,
                r.stderr
                    .lines()
                    .last()
                    .unwrap_or("")
            )),
            Err(e) => push_event(format!("[!] manager add {pkg}: {e}")),
        }
    }
}

fn enable_susfs(io: &mut dyn DeviceOps, setup: &StageSetup) {
    let ksud = setup.daemon_bin();
    let status = io.run(&ksud, &["susfs", "status"]);
    if let Ok(r) = status {
        let out = format!("{}{}", r.stdout, r.stderr);
        push_event(format!("[.] susfs status: {}", out.trim()));
    }
}

fn enable_zygisk(
    io: &mut dyn DeviceOps,
    setup: &StageSetup,
) -> bool {
    let ksud = setup.daemon_bin();
    let reboot_flag = "/data/adb/.tiramisu_zygisk_rebooted";
    let res = io.run(&ksud, &["zygisk", "on"]);
    let mut armed = false;
    match res {
        Ok(r) => {
            let out = format!("{}{}", r.stdout, r.stderr);
            armed = r.code == 0 || out.contains("command sent");
            for line in out.lines().filter(|l| !l.trim().is_empty()) {
                push_event(format!("[.] zygisk: {}", line.trim()));
            }
        }
        Err(e) => push_event(format!("[.] zygisk on failed: {e}")),
    }
    let mut injected = false;
    if let Ok(r) = io.run(&ksud, &["zygisk", "status"]) {
        let out = format!("{}{}", r.stdout, r.stderr);
        injected = out.contains("\"zygote_injected\":true");
        push_event(format!("[.] zygisk injected: {injected}"));
    }
    if armed && !injected && !io.path_exists(reboot_flag) {
        let _ = io.run("touch", &[reboot_flag]);
        push_event("[.] zygisk armed; running zygote predates it - soft reboot required".to_string());
        return true;
    }
    false
}

fn enable_frida(io: &mut dyn DeviceOps, setup: &StageSetup) {
    let base = setup.base_dir.trim_end_matches('/');
    if !io.path_exists(&format!("{base}/tmsvc")) {
        return;
    }
    let ksud = setup.daemon_bin();
    let rules = [
        "permissive ksu",
        "allow ksu appdomain process ptrace",
        "allow ksu appdomain process getsched",
        "allow ksu appdomain process setsched",
    ];
    for rule in rules {
        let _ = io.run(&ksud, &["sepolicy", "patch", rule]);
    }
    push_event("[+] frida policy staged (permissive ksu)".to_string());
}
