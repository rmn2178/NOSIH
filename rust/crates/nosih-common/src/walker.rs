use std::fs;
use std::io;
use std::path::{Path, PathBuf};

/// Default directory names skipped during recursive traversal.
pub const DEFAULT_SKIP_DIRS: &[&str] = &[
    ".git",
    "build",
    "__pycache__",
    ".gradle",
    ".idea",
    "target",
];

/// Configuration options for recursive directory walking.
#[derive(Debug, Clone)]
pub struct WalkOptions {
    pub skip_dirs: Vec<String>,
    pub sort_entries: bool,
}

impl Default for WalkOptions {
    fn default() -> Self {
        Self {
            skip_dirs: DEFAULT_SKIP_DIRS.iter().map(|s| (*s).to_string()).collect(),
            sort_entries: false,
        }
    }
}

impl WalkOptions {
    pub fn sorted() -> Self {
        Self {
            sort_entries: true,
            ..Self::default()
        }
    }

    pub fn should_skip_dir(&self, name: &str) -> bool {
        self.skip_dirs.iter().any(|s| s == name)
    }
}

/// Recursively walks `root` and collects all regular file paths, skipping default ignored directories.
pub fn walk_files(root: &Path) -> io::Result<Vec<PathBuf>> {
    walk_files_with_options(root, &WalkOptions::default())
}

/// Recursively walks `root` using the provided `WalkOptions`.
pub fn walk_files_with_options(root: &Path, options: &WalkOptions) -> io::Result<Vec<PathBuf>> {
    let mut out = Vec::new();
    if !root.is_dir() {
        return Ok(out);
    }
    walk_inner(root, options, &mut out)?;
    Ok(out)
}

fn walk_inner(dir: &Path, options: &WalkOptions, out: &mut Vec<PathBuf>) -> io::Result<()> {
    let read_dir = match fs::read_dir(dir) {
        Ok(rd) => rd,
        Err(_) => return Ok(()),
    };

    let mut entries: Vec<fs::DirEntry> = Vec::new();
    for entry in read_dir {
        if let Ok(e) = entry {
            entries.push(e);
        }
    }

    if options.sort_entries {
        entries.sort_by_key(|e| e.file_name());
    }

    for entry in entries {
        let ft = match entry.file_type() {
            Ok(ft) => ft,
            Err(_) => continue,
        };
        let path = entry.path();
        if ft.is_dir() {
            if let Some(name) = entry.file_name().to_str() {
                if options.should_skip_dir(name) {
                    continue;
                }
            }
            walk_inner(&path, options, out)?;
        } else if ft.is_file() {
            out.push(path);
        } else if ft.is_symlink() {
            if let Ok(meta) = fs::metadata(&path) {
                if meta.is_file() {
                    out.push(path);
                }
            }
        }
    }
    Ok(())
}

/// Recursively walks `root` and collects files whose lowercase extension (without dot) is NOT in `skip_exts`.
pub fn walk_files_excluding_exts(
    root: &Path,
    options: &WalkOptions,
    skip_exts: &[&str],
) -> io::Result<Vec<PathBuf>> {
    let all = walk_files_with_options(root, options)?;
    let filtered = all
        .into_iter()
        .filter(|p| {
            let ext = p
                .extension()
                .and_then(|e| e.to_str())
                .map(|s| s.to_ascii_lowercase());
            match ext {
                Some(ref e) => !skip_exts.iter().any(|s| *s == e.as_str()),
                None => true,
            }
        })
        .collect();
    Ok(filtered)
}

/// Counts all files recursively under `root` without skipping any subdirectories (mirrors `os.walk`).
pub fn count_all_files_unfiltered(root: &Path) -> usize {
    if !root.is_dir() {
        return 0;
    }
    let mut stack = vec![root.to_path_buf()];
    let mut count = 0usize;
    while let Some(dir) = stack.pop() {
        let rd = match fs::read_dir(&dir) {
            Ok(rd) => rd,
            Err(_) => continue,
        };
        for entry in rd.flatten() {
            if let Ok(ft) = entry.file_type() {
                if ft.is_dir() {
                    stack.push(entry.path());
                } else {
                    count += 1;
                }
            }
        }
    }
    count
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn make_temp_dir(tag: &str) -> PathBuf {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let dir = std::env::temp_dir().join(format!(
            "nosih_common_walker_{}_{}_{}",
            tag,
            std::process::id(),
            nanos
        ));
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn test_walk_skips_ignored_dirs() {
        let root = make_temp_dir("skips");
        fs::create_dir_all(root.join("src/pkg")).unwrap();
        fs::write(root.join("src/pkg/Main.kt"), "package pkg").unwrap();
        fs::write(root.join("src/README.md"), "hello").unwrap();

        for ignored in DEFAULT_SKIP_DIRS {
            let d = root.join(ignored);
            fs::create_dir_all(&d).unwrap();
            fs::write(d.join("ignored.txt"), "skip me").unwrap();
        }

        let files = walk_files_with_options(&root, &WalkOptions::sorted()).unwrap();
        assert_eq!(files.len(), 2);
        assert!(files.iter().all(|p| !p.to_string_lossy().contains("ignored.txt")));

        let no_md = walk_files_excluding_exts(&root, &WalkOptions::sorted(), &["md"]).unwrap();
        assert_eq!(no_md.len(), 1);
        assert!(no_md[0].ends_with("Main.kt"));

        let total = count_all_files_unfiltered(&root);
        assert_eq!(total, 2 + DEFAULT_SKIP_DIRS.len());

        let _ = fs::remove_dir_all(&root);
    }
}
