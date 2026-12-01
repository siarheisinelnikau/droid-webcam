//! Holds the desktop host slot for commands that own the receiver or camera.

use droid_webcam::protocol::Result;

pub(super) fn run(action: impl FnOnce() -> Result<()>) -> Result<()> {
    let Some(_primary) = acquire()? else {
        eprintln!("Droid Webcam is already running. Stop the active host and try again.");
        return Ok(());
    };
    action()
}

#[cfg(target_os = "linux")]
fn acquire() -> Result<Option<std::os::unix::net::UnixListener>> {
    use std::{
        io::ErrorKind,
        os::{
            linux::net::SocketAddrExt,
            unix::net::{SocketAddr, UnixListener},
        },
    };

    // The kernel removes an abstract socket when its last handle closes,
    // including after forced termination. This listener does not accept traffic.
    let address = SocketAddr::from_abstract_name(b"com.droidwebcam.desktop")?;
    match UnixListener::bind_addr(&address) {
        Ok(listener) => Ok(Some(listener)),
        Err(error) if error.kind() == ErrorKind::AddrInUse => Ok(None),
        Err(error) => Err(format!("could not reserve the Droid Webcam host: {error}").into()),
    }
}

#[cfg(windows)]
struct Instance {
    handle: windows::Win32::Foundation::HANDLE,
    owned: bool,
}

#[cfg(windows)]
impl Drop for Instance {
    fn drop(&mut self) {
        use windows::Win32::{Foundation::CloseHandle, System::Threading::ReleaseMutex};
        // SAFETY: the live handle belongs to this guard, which stays on the
        // thread that waited on the mutex.
        unsafe {
            if self.owned {
                let _ = ReleaseMutex(self.handle);
            }
            let _ = CloseHandle(self.handle);
        }
    }
}

#[cfg(windows)]
fn acquire() -> Result<Option<Instance>> {
    use windows::{
        Win32::{
            Foundation::{WAIT_ABANDONED, WAIT_OBJECT_0, WAIT_TIMEOUT},
            System::Threading::{
                CreateMutexExW, MUTEX_MODIFY_STATE, SYNCHRONIZATION_SYNCHRONIZE,
                WaitForSingleObject,
            },
        },
        core::w,
    };

    // SAFETY: default security attributes and a static null-terminated name.
    let handle = unsafe {
        CreateMutexExW(
            None,
            w!(r"Local\com.droidwebcam.desktop"),
            0,
            SYNCHRONIZATION_SYNCHRONIZE.0 | MUTEX_MODIFY_STATE.0,
        )
    }
    .map_err(|error| format!("could not reserve the Droid Webcam host: {error}"))?;
    let mut instance = Instance {
        handle,
        owned: false,
    };
    // SAFETY: this guard retains the handle until it releases ownership.
    match unsafe { WaitForSingleObject(handle, 0) } {
        WAIT_OBJECT_0 | WAIT_ABANDONED => {
            instance.owned = true;
            Ok(Some(instance))
        }
        WAIT_TIMEOUT => Ok(None),
        _ => Err(format!(
            "could not lock the Droid Webcam host: {}",
            windows::core::Error::from_thread()
        )
        .into()),
    }
}
