use std::ffi::{CStr, CString};
use std::os::raw::{c_char, c_double, c_int, c_void};
use std::ptr;

#[repr(C)]
pub struct sqlite3 {
    _private: [u8; 0],
}

#[repr(C)]
pub struct sqlite3_stmt {
    _private: [u8; 0],
}

pub const SQLITE_OK: c_int = 0;
pub const SQLITE_ROW: c_int = 100;
pub const SQLITE_DONE: c_int = 101;

type SqliteDestructor = Option<extern "C" fn(*mut c_void)>;

fn sqlite_transient() -> SqliteDestructor {
    // SQLITE_TRANSIENT is ((sqlite3_destructor_type)-1) in sqlite3.h
    unsafe { std::mem::transmute::<*const c_void, SqliteDestructor>((-1isize) as *const c_void) }
}

#[link(name = "sqlite3")]
extern "C" {
    pub fn sqlite3_open(filename: *const c_char, pp_db: *mut *mut sqlite3) -> c_int;
    pub fn sqlite3_close(db: *mut sqlite3) -> c_int;
    pub fn sqlite3_exec(
        db: *mut sqlite3,
        sql: *const c_char,
        callback: Option<
            extern "C" fn(*mut c_void, c_int, *mut *mut c_char, *mut *mut c_char) -> c_int,
        >,
        arg: *mut c_void,
        errmsg: *mut *mut c_char,
    ) -> c_int;
    pub fn sqlite3_free(ptr: *mut c_void);
    pub fn sqlite3_errmsg(db: *mut sqlite3) -> *const c_char;
    pub fn sqlite3_prepare_v2(
        db: *mut sqlite3,
        z_sql: *const c_char,
        n_byte: c_int,
        pp_stmt: *mut *mut sqlite3_stmt,
        pz_tail: *mut *const c_char,
    ) -> c_int;
    pub fn sqlite3_step(stmt: *mut sqlite3_stmt) -> c_int;
    pub fn sqlite3_finalize(stmt: *mut sqlite3_stmt) -> c_int;
    pub fn sqlite3_reset(stmt: *mut sqlite3_stmt) -> c_int;
    pub fn sqlite3_clear_bindings(stmt: *mut sqlite3_stmt) -> c_int;
    pub fn sqlite3_bind_text(
        stmt: *mut sqlite3_stmt,
        idx: c_int,
        text: *const c_char,
        n: c_int,
        destructor: SqliteDestructor,
    ) -> c_int;
    pub fn sqlite3_bind_int64(stmt: *mut sqlite3_stmt, idx: c_int, val: i64) -> c_int;
    pub fn sqlite3_bind_double(stmt: *mut sqlite3_stmt, idx: c_int, val: c_double) -> c_int;
    pub fn sqlite3_bind_blob(
        stmt: *mut sqlite3_stmt,
        idx: c_int,
        data: *const c_void,
        n: c_int,
        destructor: SqliteDestructor,
    ) -> c_int;
    pub fn sqlite3_column_int64(stmt: *mut sqlite3_stmt, col: c_int) -> i64;
    pub fn sqlite3_column_text(stmt: *mut sqlite3_stmt, col: c_int) -> *const u8;
    pub fn sqlite3_column_bytes(stmt: *mut sqlite3_stmt, col: c_int) -> c_int;
    pub fn sqlite3_last_insert_rowid(db: *mut sqlite3) -> i64;
}

/// Safe RAII wrapper around a raw `sqlite3*` database connection.
pub struct SqliteConn {
    db: *mut sqlite3,
}

impl SqliteConn {
    pub fn open_in_memory() -> Result<Self, String> {
        Self::open(":memory:")
    }

    pub fn open(path: &str) -> Result<Self, String> {
        let c_path = CString::new(path).map_err(|e| format!("invalid db path: {}", e))?;
        let mut db: *mut sqlite3 = ptr::null_mut();
        let rc = unsafe { sqlite3_open(c_path.as_ptr(), &mut db) };
        if rc != SQLITE_OK {
            let msg = if !db.is_null() {
                let err_ptr = unsafe { sqlite3_errmsg(db) };
                let s = if err_ptr.is_null() {
                    format!("sqlite3_open failed with code {}", rc)
                } else {
                    unsafe { CStr::from_ptr(err_ptr) }
                        .to_string_lossy()
                        .into_owned()
                };
                unsafe { sqlite3_close(db) };
                s
            } else {
                format!("sqlite3_open failed with code {}", rc)
            };
            return Err(msg);
        }
        Ok(Self { db })
    }

    pub fn errmsg(&self) -> String {
        let ptr = unsafe { sqlite3_errmsg(self.db) };
        if ptr.is_null() {
            return "unknown sqlite error".to_string();
        }
        unsafe { CStr::from_ptr(ptr) }
            .to_string_lossy()
            .into_owned()
    }

    pub fn exec(&self, sql: &str) -> Result<(), String> {
        let c_sql = CString::new(sql).map_err(|e| format!("SQL contains NUL byte: {}", e))?;
        let mut errmsg: *mut c_char = ptr::null_mut();
        let rc = unsafe { sqlite3_exec(self.db, c_sql.as_ptr(), None, ptr::null_mut(), &mut errmsg) };
        if rc != SQLITE_OK {
            let msg = if !errmsg.is_null() {
                let s = unsafe { CStr::from_ptr(errmsg) }.to_string_lossy().into_owned();
                unsafe { sqlite3_free(errmsg as *mut c_void) };
                s
            } else {
                self.errmsg()
            };
            return Err(format!("sqlite3_exec error ({}): {} | SQL: {}", rc, msg, sql));
        }
        Ok(())
    }

    pub fn prepare(&self, sql: &str) -> Result<Statement<'_>, String> {
        let sql_len = c_int::try_from(sql.len())
            .map_err(|_| "SQL length exceeds c_int::MAX".to_string())?;
        let mut stmt: *mut sqlite3_stmt = ptr::null_mut();
        let rc = unsafe {
            sqlite3_prepare_v2(
                self.db,
                sql.as_ptr() as *const c_char,
                sql_len,
                &mut stmt,
                ptr::null_mut(),
            )
        };
        if rc != SQLITE_OK || stmt.is_null() {
            if !stmt.is_null() {
                unsafe {
                    sqlite3_finalize(stmt);
                }
            }
            return Err(format!(
                "sqlite3_prepare_v2 error ({}): {} | SQL: {}",
                rc,
                self.errmsg(),
                sql
            ));
        }
        Ok(Statement { conn: self, stmt })
    }

    pub fn last_insert_rowid(&self) -> i64 {
        unsafe { sqlite3_last_insert_rowid(self.db) }
    }
}

impl Drop for SqliteConn {
    fn drop(&mut self) {
        if !self.db.is_null() {
            unsafe {
                sqlite3_close(self.db);
            }
            self.db = ptr::null_mut();
        }
    }
}

/// Safe RAII wrapper around a prepared `sqlite3_stmt*`.
pub struct Statement<'a> {
    conn: &'a SqliteConn,
    stmt: *mut sqlite3_stmt,
}

impl<'a> Statement<'a> {
    pub fn bind_text(&mut self, idx: c_int, text: &str) -> Result<(), String> {
        let text_len = c_int::try_from(text.len())
            .map_err(|_| "text length exceeds c_int::MAX".to_string())?;
        let rc = unsafe {
            sqlite3_bind_text(
                self.stmt,
                idx,
                text.as_ptr() as *const c_char,
                text_len,
                sqlite_transient(),
            )
        };
        if rc != SQLITE_OK {
            return Err(format!("bind_text({}) failed: {}", idx, self.conn.errmsg()));
        }
        Ok(())
    }

    pub fn bind_i64(&mut self, idx: c_int, val: i64) -> Result<(), String> {
        let rc = unsafe { sqlite3_bind_int64(self.stmt, idx, val) };
        if rc != SQLITE_OK {
            return Err(format!("bind_i64({}) failed: {}", idx, self.conn.errmsg()));
        }
        Ok(())
    }

    pub fn bind_f64(&mut self, idx: c_int, val: f64) -> Result<(), String> {
        let rc = unsafe { sqlite3_bind_double(self.stmt, idx, val) };
        if rc != SQLITE_OK {
            return Err(format!("bind_f64({}) failed: {}", idx, self.conn.errmsg()));
        }
        Ok(())
    }

    pub fn bind_blob(&mut self, idx: c_int, blob: &[u8]) -> Result<(), String> {
        let blob_len = c_int::try_from(blob.len())
            .map_err(|_| "blob length exceeds c_int::MAX".to_string())?;
        let rc = unsafe {
            sqlite3_bind_blob(
                self.stmt,
                idx,
                blob.as_ptr() as *const c_void,
                blob_len,
                sqlite_transient(),
            )
        };
        if rc != SQLITE_OK {
            return Err(format!("bind_blob({}) failed: {}", idx, self.conn.errmsg()));
        }
        Ok(())
    }

    /// Steps the statement, returning `Ok(true)` for `SQLITE_ROW`, `Ok(false)` for `SQLITE_DONE`.
    pub fn step(&mut self) -> Result<bool, String> {
        let rc = unsafe { sqlite3_step(self.stmt) };
        match rc {
            SQLITE_ROW => Ok(true),
            SQLITE_DONE => Ok(false),
            _ => Err(format!("sqlite3_step error ({}): {}", rc, self.conn.errmsg())),
        }
    }

    pub fn reset(&mut self) -> Result<(), String> {
        let rc = unsafe { sqlite3_reset(self.stmt) };
        if rc != SQLITE_OK {
            return Err(format!("sqlite3_reset error ({}): {}", rc, self.conn.errmsg()));
        }
        let rc2 = unsafe { sqlite3_clear_bindings(self.stmt) };
        if rc2 != SQLITE_OK {
            return Err(format!(
                "sqlite3_clear_bindings error ({}): {}",
                rc2,
                self.conn.errmsg()
            ));
        }
        Ok(())
    }

    pub fn column_i64(&self, col: c_int) -> i64 {
        unsafe { sqlite3_column_int64(self.stmt, col) }
    }

    pub fn column_text(&self, col: c_int) -> String {
        unsafe {
            let ptr = sqlite3_column_text(self.stmt, col);
            if ptr.is_null() {
                return String::new();
            }
            let raw_len = sqlite3_column_bytes(self.stmt, col);
            if raw_len <= 0 {
                return String::new();
            }
            let slice = std::slice::from_raw_parts(ptr, raw_len as usize);
            String::from_utf8_lossy(slice).into_owned()
        }
    }
}

impl<'a> Drop for Statement<'a> {
    fn drop(&mut self) {
        if !self.stmt.is_null() {
            unsafe {
                sqlite3_finalize(self.stmt);
            }
            self.stmt = ptr::null_mut();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn test_sqlite_ffi_crud_and_fts4() {
        let conn = SqliteConn::open_in_memory().unwrap();
        conn.exec("CREATE TABLE items (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, score REAL NOT NULL, payload BLOB)").unwrap();
        conn.exec("CREATE VIRTUAL TABLE items_fts USING fts4(name)").unwrap();

        {
            let mut ins = conn
                .prepare("INSERT INTO items(name, score, payload) VALUES(?, ?, ?)")
                .unwrap();
            ins.bind_text(1, "South Indian filter coffee").unwrap();
            ins.bind_f64(2, 0.99).unwrap();
            ins.bind_blob(3, &[1u8, 2, 3, 4]).unwrap();
            assert!(!ins.step().unwrap());
        }
        let rowid = conn.last_insert_rowid();
        assert_eq!(rowid, 1);

        conn.exec("INSERT INTO items_fts(docid, name) SELECT id, name FROM items")
            .unwrap();

        let mut q = conn
            .prepare("SELECT docid FROM items_fts WHERE items_fts MATCH ?")
            .unwrap();
        q.bind_text(1, "coffee").unwrap();
        assert!(q.step().unwrap());
        assert_eq!(q.column_i64(0), 1);
        assert_eq!(q.column_text(99), "");
        assert!(!q.step().unwrap());

        q.reset().unwrap();
        q.bind_text(1, "filter").unwrap();
        assert!(q.step().unwrap());
        assert_eq!(q.column_i64(0), 1);

        assert!(SqliteConn::open("bad\0path").is_err());
        assert!(conn.exec("SELECT 1;\0").is_err());
        assert!(conn.prepare("").is_err());
    }
}
