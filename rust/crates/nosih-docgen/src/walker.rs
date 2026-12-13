//! Deterministic repository file walker for the NOSIH monorepo.
//!
//! Traverses every directory under the repository root while skipping only
//! build/VCS/IDE metadata directories (`.git`, `build`, `target`, `__pycache__`,
//! `.gradle`, `.idea`), returning a lexicographically sorted list of all files.

use std::fs;
use std::io;
use std::path::{Path, PathBuf};

/// Directory names excluded from repository scanning.
pub const SKIP_DIRS: &[&str] = &[
    ".git",
    "build",
    "target",
    "__pycache__",
    ".gradle",
    ".idea",
];

/// A single discovered file in the repository.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DiscoveredFile {
    /// Absolute or repo-joined filesystem path used to read the file.
    pub abs_path: PathBuf,
    /// Forward-slash normalized path relative to the repository root.
    pub rel_path: String,
}

/// Returns `true` if `dir_name` is in [`SKIP_DIRS`].
pub fn is_skipped_dir(dir_name: &str) -> bool {
    SKIP_DIRS.iter().any(|&skip| skip == dir_name)
}

/// Walks `repo_root` iteratively and returns every non-skipped file sorted by `rel_path`.
pub fn walk_repo(repo_root: &Path) -> io::Result<Vec<DiscoveredFile>> {
    let mut results = Vec::with_capacity(4096);
    let mut stack: Vec<(PathBuf, String)> = Vec::new();
    stack.push((repo_root.to_path_buf(), String::new()));

    while let Some((dir_path, rel_prefix)) = stack.pop() {
        let entries = fs::read_dir(&dir_path)?;
        for entry_res in entries {
            let entry = entry_res?;
            let file_type = entry.file_type()?;
            let name_os = entry.file_name();
            let name = name_os.to_string_lossy();

            if file_type.is_dir() {
                if is_skipped_dir(&name) {
                    continue;
                }
                let next_rel = if rel_prefix.is_empty() {
                    name.into_owned()
                } else {
                    format!("{}/{}", rel_prefix, name)
                };
                stack.push((entry.path(), next_rel));
            } else if file_type.is_file() {
                let rel_path = if rel_prefix.is_empty() {
                    name.into_owned()
                } else {
                    format!("{}/{}", rel_prefix, name)
                };
                results.push(DiscoveredFile {
                    abs_path: entry.path(),
                    rel_path,
                });
            } else if file_type.is_symlink() {
                // Follow symlinks only if they resolve to a regular file (avoid directory cycles).
                if let Ok(meta) = fs::metadata(entry.path()) {
                    if meta.is_file() {
                        let rel_path = if rel_prefix.is_empty() {
                            name.into_owned()
                        } else {
                            format!("{}/{}", rel_prefix, name)
                        };
                        results.push(DiscoveredFile {
                            abs_path: entry.path(),
                            rel_path,
                        });
                    }
                }
            }
        }
    }

    results.sort_by(|a, b| a.rel_path.cmp(&b.rel_path));
    Ok(results)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn make_temp_dir(label: &str) -> PathBuf {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let dir = std::env::temp_dir().join(format!(
            "nosih_docgen_walker_{}_{}_{}",
            label,
            std::process::id(),
            nanos
        ));
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn skips_only_excluded_directories_not_files() {
        let root = make_temp_dir("skip_test");
        fs::create_dir_all(root.join(".git/objects")).unwrap();
        fs::create_dir_all(root.join("build/outputs")).unwrap();
        fs::create_dir_all(root.join("target/release")).unwrap();
        fs::create_dir_all(root.join("__pycache__")).unwrap();
        fs::create_dir_all(root.join(".gradle/caches")).unwrap();
        fs::create_dir_all(root.join(".idea")).unwrap();
        fs::create_dir_all(root.join("app/src")).unwrap();

        fs::write(root.join(".git/objects/abc"), "ignored").unwrap();
        fs::write(root.join("build/outputs/app.apk"), "ignored").unwrap();
        fs::write(root.join("target/release/bin"), "ignored").unwrap();
        fs::write(root.join("__pycache__/mod.pyc"), "ignored").unwrap();
        fs::write(root.join(".gradle/caches/x"), "ignored").unwrap();
        fs::write(root.join(".idea/workspace.xml"), "ignored").unwrap();

        fs::write(root.join("build.gradle.kts"), "// kept").unwrap();
        fs::write(root.join("app/src/Main.kt"), "package com.nosih").unwrap();
        fs::write(root.join(".github_note.md"), "# note").unwrap();

        let found = walk_repo(&root).unwrap();
        let rels: Vec<&str> = found.iter().map(|f| f.rel_path.as_str()).collect();
        assert_eq!(
            rels,
            vec![".github_note.md", "app/src/Main.kt", "build.gradle.kts"]
        );

        let _ = fs::remove_dir_all(&root);
    }
}
