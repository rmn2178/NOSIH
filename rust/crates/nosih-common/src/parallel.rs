use std::sync::atomic::{AtomicUsize, Ordering};
use std::thread;

/// Returns the detected hardware parallelism count, defaulting to 4 if unavailable.
pub fn worker_count() -> usize {
    thread::available_parallelism()
        .map(|n| n.get())
        .unwrap_or(4)
}

/// Maps `f` over `items` in parallel using `std::thread::scope` (Rust 1.63+) with dynamic
/// work-stealing batching, preserving exact input order in the returned `Vec<R>`.
pub fn par_map<T, R, F>(items: &[T], f: F) -> Vec<R>
where
    T: Sync,
    R: Send,
    F: Fn(&T) -> R + Sync,
{
    let len = items.len();
    if len == 0 {
        return Vec::new();
    }
    let threads = worker_count().min(len);
    if threads <= 1 || len <= 2 {
        return items.iter().map(f).collect();
    }

    let next_idx = AtomicUsize::new(0);
    let chunk_size = if len >= threads * 32 {
        16
    } else if len >= threads * 8 {
        4
    } else {
        1
    };

    let f_ref = &f;
    let next_ref = &next_idx;

    let mut per_thread_results: Vec<Vec<(usize, R)>> = thread::scope(|scope| {
        let mut handles = Vec::with_capacity(threads);
        for _ in 0..threads {
            handles.push(scope.spawn(move || {
                let mut local: Vec<(usize, R)> = Vec::new();
                loop {
                    let start = next_ref.fetch_add(chunk_size, Ordering::Relaxed);
                    if start >= len {
                        break;
                    }
                    let end = start.saturating_add(chunk_size).min(len);
                    for i in start..end {
                        local.push((i, f_ref(&items[i])));
                    }
                }
                local
            }));
        }
        let mut collected = Vec::with_capacity(threads);
        for h in handles {
            collected.push(h.join().expect("par_map worker thread panicked"));
        }
        collected
    });

    let mut slots: Vec<Option<R>> = Vec::with_capacity(len);
    slots.resize_with(len, || None);
    for mut batch in per_thread_results.drain(..) {
        for (idx, val) in batch.drain(..) {
            slots[idx] = Some(val);
        }
    }

    slots
        .into_iter()
        .map(|opt| opt.expect("every par_map slot must be filled"))
        .collect()
}

/// Executes `f` on every element of `items` in parallel using `std::thread::scope`.
pub fn par_for_each<T, F>(items: &[T], f: F)
where
    T: Sync,
    F: Fn(&T) + Sync,
{
    let len = items.len();
    if len == 0 {
        return;
    }
    let threads = worker_count().min(len);
    if threads <= 1 || len <= 2 {
        for item in items {
            f(item);
        }
        return;
    }

    let next_idx = AtomicUsize::new(0);
    let chunk_size = if len >= threads * 32 { 16 } else { 1 };
    let f_ref = &f;
    let next_ref = &next_idx;

    thread::scope(|scope| {
        for _ in 0..threads {
            scope.spawn(move || loop {
                let start = next_ref.fetch_add(chunk_size, Ordering::Relaxed);
                if start >= len {
                    break;
                }
                let end = start.saturating_add(chunk_size).min(len);
                for item in &items[start..end] {
                    f_ref(item);
                }
            });
        }
    });
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_par_map_preserves_order() {
        let input: Vec<u64> = (0..1000).collect();
        let output = par_map(&input, |&x| x * x + 1);
        assert_eq!(output.len(), 1000);
        for (i, &val) in output.iter().enumerate() {
            let x = i as u64;
            assert_eq!(val, x * x + 1);
        }
    }

    #[test]
    fn test_par_map_edge_cases() {
        let empty: Vec<i32> = Vec::new();
        assert!(par_map(&empty, |&x| x * 2).is_empty());

        let single = vec![42];
        assert_eq!(par_map(&single, |&x| x + 1), vec![43]);
    }

    #[test]
    fn test_par_for_each_sum() {
        let input: Vec<usize> = (1..=500).collect();
        let sum = AtomicUsize::new(0);
        par_for_each(&input, |&x| {
            sum.fetch_add(x, Ordering::Relaxed);
        });
        assert_eq!(sum.load(Ordering::Relaxed), 500 * 501 / 2);
    }
}
