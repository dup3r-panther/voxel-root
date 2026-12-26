


use std::fmt;

#[derive(Debug)]
pub struct ModuleError(pub String);

impl fmt::Display for ModuleError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str(&self.0)
    }
}

impl std::error::Error for ModuleError {}


pub fn load_module_510(path: &str, params: &str) -> Result<(), ModuleError> {
    imp::load(path, params)
}

mod imp {
    use super::ModuleError;
    use std::ffi::CString;
    use std::fs::{self, File};
    use std::io::{ErrorKind, Read, Seek, SeekFrom};
    #[cfg(unix)]
    use std::os::unix::fs::OpenOptionsExt;

    const SHT_SYMTAB: u32 = 2;
    const SHN_UNDEF: u16 = 0;
    const SHN_ABS: u16 = 0xfff1;

    struct SecHeader {
        name: String,
        sh_type: u32,
        offset: usize,
        size: usize,
        link: u32,
        addralign: usize,
        hdr_off: usize,
    }

    struct RawObject<'a> {
        buf: &'a [u8],
        sections: Vec<SecHeader>,
    }

    fn u16_at(buf: &[u8], off: usize) -> Result<u16, ModuleError> {
        buf.get(off..off + 2)
            .and_then(|b| b.try_into().ok())
            .map(u16::from_le_bytes)
            .ok_or_else(|| ModuleError(format!("ELF read u16 out of range at 0x{off:x}")))
    }

    fn u32_at(buf: &[u8], off: usize) -> Result<u32, ModuleError> {
        buf.get(off..off + 4)
            .and_then(|b| b.try_into().ok())
            .map(u32::from_le_bytes)
            .ok_or_else(|| ModuleError(format!("ELF read u32 out of range at 0x{off:x}")))
    }

    fn u64_at(buf: &[u8], off: usize) -> Result<u64, ModuleError> {
        buf.get(off..off + 8)
            .and_then(|b| b.try_into().ok())
            .map(u64::from_le_bytes)
            .ok_or_else(|| ModuleError(format!("ELF read u64 out of range at 0x{off:x}")))
    }

    fn cstr(buf: &[u8], off: usize) -> String {
        if off >= buf.len() {
            return String::new();
        }
        let end = buf[off..]
            .iter()
            .position(|&b| b == 0)
            .map(|p| off + p)
            .unwrap_or(buf.len());
        String::from_utf8_lossy(&buf[off..end]).into_owned()
    }

    impl<'a> RawObject<'a> {
        fn parse(buf: &'a [u8]) -> Result<Self, ModuleError> {
            if buf.len() < 64 || &buf[..4] != b"\x7fELF" {
                return Err(ModuleError("module is not an ELF file".into()));
            }
            if buf[4] != 2 || buf[5] != 1 {
                return Err(ModuleError("module is not ELF64 little-endian".into()));
            }
            let e_type = u16_at(buf, 16)?;
            if e_type != 1 {
                return Err(ModuleError(format!(
                    "module is not an ET_REL object (e_type={e_type})"
                )));
            }
            let e_shoff = u64_at(buf, 40)? as usize;
            let e_shentsize = u16_at(buf, 58)? as usize;
            let e_shnum = u16_at(buf, 60)? as usize;
            let e_shstrndx = u16_at(buf, 62)? as usize;
            if e_shentsize < 64 || e_shnum == 0 || e_shstrndx >= e_shnum {
                return Err(ModuleError("malformed ELF section table".into()));
            }
            let table_end = e_shoff
                .checked_add(e_shnum * e_shentsize)
                .ok_or_else(|| ModuleError("ELF section table overflow".into()))?;
            if table_end > buf.len() {
                return Err(ModuleError("ELF section table outside module".into()));
            }
            let mut raw = Vec::with_capacity(e_shnum);
            for i in 0..e_shnum {
                let h = e_shoff + i * e_shentsize;
                raw.push((
                    u32_at(buf, h)?,
                    u32_at(buf, h + 4)?,
                    u64_at(buf, h + 24)? as usize,
                    u64_at(buf, h + 32)? as usize,
                    u32_at(buf, h + 40)?,
                    u64_at(buf, h + 48)? as usize,
                    h,
                ));
            }
            let shstr = &raw[e_shstrndx];
            if shstr.2 + shstr.3 > buf.len() {
                return Err(ModuleError("ELF shstrtab outside module".into()));
            }
            let shstr_bytes = &buf[shstr.2..shstr.2 + shstr.3];
            let sections = raw
                .into_iter()
                .map(
                    |(name_off, sh_type, offset, size, link, addralign, hdr_off)| SecHeader {
                        name: cstr(shstr_bytes, name_off as usize),
                        sh_type,
                        offset,
                        size,
                        link,
                        addralign,
                        hdr_off,
                    },
                )
                .collect();
            Ok(Self { buf, sections })
        }

        fn section(&self, name: &str) -> Option<&SecHeader> {
            self.sections.iter().find(|s| s.name == name)
        }
    }

    fn write_u64(buf: &mut [u8], off: usize, value: u64) -> Result<(), ModuleError> {
        let dst = buf
            .get_mut(off..off + 8)
            .ok_or_else(|| ModuleError(format!("ELF write u64 out of range at 0x{off:x}")))?;
        dst.copy_from_slice(&value.to_le_bytes());
        Ok(())
    }


    struct KptrGuard {
        old: Option<String>,
    }

    impl KptrGuard {
        fn engage() -> Self {
            let old = fs::read_to_string("/proc/sys/kernel/kptr_restrict").ok();
            let _ = fs::write("/proc/sys/kernel/kptr_restrict", "1");
            Self { old }
        }
    }

    impl Drop for KptrGuard {
        fn drop(&mut self) {
            if let Some(old) = &self.old {
                let _ = fs::write("/proc/sys/kernel/kptr_restrict", old);
            }
        }
    }


    fn clean_symbol_name(name: &str) -> &str {
        if let Some(pos) = name.find('$') {
            &name[..pos]
        } else if let Some(pos) = name.find(".llvm.") {
            &name[..pos]
        } else {
            name
        }
    }

    fn lookup_kernel_symbols(names: &[String]) -> Result<Vec<Option<u64>>, ModuleError> {
        use std::collections::{HashMap, HashSet};
        let mut wanted: HashSet<&str> = names.iter().map(String::as_str).collect();
        let mut found: HashMap<&str, u64> = HashMap::new();
        if wanted.is_empty() {
            return Ok(Vec::new());
        }
        let _guard = KptrGuard::engage();
        let text = fs::read_to_string("/proc/kallsyms")
            .map_err(|e| ModuleError(format!("read /proc/kallsyms: {e}")))?;
        for line in text.lines() {
            let mut it = line.split_whitespace();
            let Some(addr_s) = it.next() else { continue };
            let Some(_kind) = it.next() else { continue };
            let Some(raw_name) = it.next() else { continue };
            let name = clean_symbol_name(raw_name);
            if !wanted.contains(name) {
                continue;
            }
            let Ok(addr) = u64::from_str_radix(addr_s, 16) else {
                continue;
            };
            if addr != 0 && wanted.remove(name) {
                found.insert(name, addr);
                if wanted.is_empty() {
                    break;
                }
            }
        }
        Ok(names.iter().map(|n| found.get(n.as_str()).copied()).collect())
    }

    fn align_up(v: usize, a: usize) -> usize {
        let a = a.max(1);
        (v + a - 1) & !(a - 1)
    }


    fn rewrite_vermagic(buffer: &mut Vec<u8>, required: &str) -> Result<(), ModuleError> {
        let (off, size, addralign, hdr_off) = {
            let obj = RawObject::parse(buffer)?;
            let modinfo = obj
                .section(".modinfo")
                .ok_or_else(|| ModuleError("module has no .modinfo section".into()))?;
            (
                modinfo.offset,
                modinfo.size,
                modinfo.addralign,
                modinfo.hdr_off,
            )
        };
        let old = &buffer[off..off + size];
        let replacement = format!("vermagic={required}");
        let mut new_modinfo = Vec::with_capacity(old.len().max(replacement.len() + 1));
        let mut replaced = false;
        for entry in old.split(|&b| b == 0) {
            if entry.is_empty() {
                continue;
            }
            if entry.starts_with(b"vermagic=") {
                if !replaced {
                    new_modinfo.extend_from_slice(replacement.as_bytes());
                    new_modinfo.push(0);
                    replaced = true;
                }
            } else {
                new_modinfo.extend_from_slice(entry);
                new_modinfo.push(0);
            }
        }
        if !replaced {
            new_modinfo.extend_from_slice(replacement.as_bytes());
            new_modinfo.push(0);
        }
        let new_off = align_up(buffer.len(), addralign.max(1));
        buffer.resize(new_off, 0);
        buffer.extend_from_slice(&new_modinfo);
        write_u64(buffer, hdr_off + 0x18, new_off as u64)?;
        write_u64(buffer, hdr_off + 0x20, new_modinfo.len() as u64)?;
        Ok(())
    }

    fn open_kmsg_tail() -> Option<File> {
        for path in ["/dev/kmsg", "/kmsg"] {
            if let Ok(mut f) = std::fs::OpenOptions::new()
                .read(true)
                .custom_flags(0x800)
                .open(path)
            {
                let _ = f.seek(SeekFrom::End(0));
                return Some(f);
            }
        }
        None
    }

    fn drain_kmsg(file: &mut File) -> String {
        let mut out = Vec::new();
        let mut record = [0u8; 8192];
        loop {
            match file.read(&mut record) {
                Ok(0) => break,
                Ok(n) => {
                    out.extend_from_slice(&record[..n]);
                    out.push(b'\n');
                }
                Err(e) if e.kind() == ErrorKind::WouldBlock => break,
                Err(_) => break,
            }
        }
        String::from_utf8_lossy(&out).into_owned()
    }


    fn scan_vermagic_hint(kmsg: &str) -> Option<String> {
        const PREFIX: &str = "version magic '";
        const SEPARATOR: &str = "' should be '";
        for record in kmsg.lines().rev() {
            let message = record
                .split_once(';')
                .map(|(_, message)| message)
                .unwrap_or(record);
            let Some(p) = message.find(PREFIX) else {
                continue;
            };
            let after = &message[p + PREFIX.len()..];
            let Some(s) = after.find(SEPARATOR) else {
                continue;
            };
            let required = &after[s + SEPARATOR.len()..];
            let Some(end) = required.find('\'') else {
                continue;
            };
            let required = &required[..end];
            if !required.is_empty() {
                return Some(required.to_owned());
            }
        }
        None
    }

    #[cfg(target_arch = "aarch64")]
    fn sys_init_module(buffer: &[u8], params: &CString) -> Result<(), i64> {
        let ret: i64;
        unsafe {
            core::arch::asm!(
                "svc 0",
                in("x8") 105u64,
                inout("x0") buffer.as_ptr() as u64 => ret,
                in("x1") buffer.len() as u64,
                in("x2") params.as_ptr() as u64,
                out("x3") _,
                options(nostack)
            );
        }
        if ret == 0 {
            Ok(())
        } else {
            Err(ret)
        }
    }

    #[cfg(not(target_arch = "aarch64"))]
    fn sys_init_module(_buffer: &[u8], _params: &CString) -> Result<(), i64> {
        Err(-38)
    }


    fn collect_undef_symbols(buffer: &[u8]) -> Result<Vec<(String, usize)>, ModuleError> {
        let obj = RawObject::parse(buffer)?;
        let symtab = obj
            .section(".symtab")
            .ok_or_else(|| ModuleError("module has no .symtab".into()))?;
        if symtab.sh_type != SHT_SYMTAB {
            return Err(ModuleError("module .symtab has wrong type".into()));
        }
        let strtab = obj
            .sections
            .get(symtab.link as usize)
            .ok_or_else(|| ModuleError("module symtab link invalid".into()))?;
        let str_bytes = obj
            .buf
            .get(strtab.offset..strtab.offset + strtab.size)
            .ok_or_else(|| ModuleError("module strtab outside buffer".into()))?;
        let mut list = Vec::new();
        for i in 1..(symtab.size / 24) {
            let off = symtab.offset + i * 24;
            let st_name = obj
                .buf
                .get(off..off + 4)
                .and_then(|b| b.try_into().ok())
                .map(u32::from_le_bytes)
                .ok_or_else(|| ModuleError("symtab entry out of range".into()))?
                as usize;
            let st_shndx = u16_at(obj.buf, off + 6)?;
            if st_shndx != SHN_UNDEF {
                continue;
            }
            let name = cstr(str_bytes, st_name);
            if !name.is_empty() {
                list.push((name, off));
            }
        }
        Ok(list)
    }


    fn bind_symbol_addrs(
        buffer: &mut [u8],
        undefined: &[(String, usize)],
        addrs: &[Option<u64>],
    ) -> Result<Vec<String>, ModuleError> {
        let mut unresolved = Vec::new();
        for ((name, off), addr) in undefined.iter().zip(addrs) {
            match addr {
                Some(addr) => {

                    buffer[*off + 6..*off + 8].copy_from_slice(&SHN_ABS.to_le_bytes());
                    write_u64(buffer, *off + 8, *addr)?;
                }
                None => unresolved.push(name.clone()),
            }
        }
        Ok(unresolved)
    }

    pub fn load(path: &str, params: &str) -> Result<(), ModuleError> {
        let mut buffer =
            fs::read(path).map_err(|e| ModuleError(format!("read module {path}: {e}")))?;


        let undefined = collect_undef_symbols(&buffer)?;
        let names: Vec<String> = undefined.iter().map(|(n, _)| n.clone()).collect();
        let addrs = lookup_kernel_symbols(&names)?;
        let unresolved = bind_symbol_addrs(&mut buffer, &undefined, &addrs)?;
        if !unresolved.is_empty() {
            return Err(ModuleError(format!(
                "unresolved kernel symbols: {}",
                unresolved.join(", ")
            )));
        }
        let params_c = CString::new(params)
            .map_err(|_| ModuleError("module parameters contain NUL".into()))?;
        let mut kmsg = open_kmsg_tail();
        match sys_init_module(&buffer, &params_c) {
            Ok(()) => Ok(()),
            Err(first) => {
                let logs = kmsg.as_mut().map(drain_kmsg).unwrap_or_default();
                let Some(required) = scan_vermagic_hint(&logs) else {
                    return Err(ModuleError(format!(
                        "init_module failed (errno {}): {}",
                        -first,
                        logs.lines().rev().take(6).collect::<Vec<_>>().join(" | ")
                    )));
                };
                rewrite_vermagic(&mut buffer, &required)?;
                match sys_init_module(&buffer, &params_c) {
                    Ok(()) => Ok(()),
                    Err(second) => Err(ModuleError(format!(
                        "init_module failed after vermagic replace (errno {})",
                        -second
                    ))),
                }
            }
        }
    }
}
