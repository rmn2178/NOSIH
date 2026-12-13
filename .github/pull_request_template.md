## What and why

## How it was tested
- [ ] `./gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest`
- [ ] `cargo test --manifest-path rust/Cargo.toml --workspace` (if touching native tooling, benchmarks, or docs)
- [ ] On a device (e.g., iQOO 16 `SM8975` / Android 17, or specify device)

## Safety
- [ ] No new path lets the model pay, delete, change security settings or send without the risk gate
- [ ] No personal data, keys, or secrets appear in logs, screenshots, or diffs
