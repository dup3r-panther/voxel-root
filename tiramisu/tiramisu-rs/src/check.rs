


pub fn parse_uid_line(output: &str) -> Option<u32> {
    for line in output.lines().rev() {
        let t = line.trim();
        if !t.is_empty() && t.chars().all(|c| c.is_ascii_digit()) {
            if let Ok(v) = t.parse::<u32>() {
                return Some(v);
            }
        }
    }
    None
}
