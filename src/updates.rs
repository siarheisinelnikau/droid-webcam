//! Checks the preview channel and installs verified portable host updates.

use droid_webcam::protocol::Result;
use ring::digest::{Context, SHA256};
use serde::Deserialize;
use std::{
    env,
    fs::{self, File, OpenOptions},
    io::{ErrorKind, Read, Write},
    path::{Path, PathBuf},
    time::{Duration, SystemTime, UNIX_EPOCH},
};

const REPO: &str = "siarheisinelnikau/droid-webcam";
const VERSION: &str = env!("CARGO_PKG_VERSION");
const DISABLED: &str = "startup-updates-disabled";
const MAX_ASSET: u64 = 64 * 1024 * 1024;

#[derive(Deserialize)]
struct Release {
    tag_name: String,
    draft: bool,
    assets: Vec<Asset>,
}

#[derive(Deserialize)]
struct Asset {
    name: String,
    state: String,
    size: u64,
    digest: Option<String>,
}

struct Update {
    tag: String,
    asset: Asset,
}

pub(super) fn run(options: &[&str]) -> Result<()> {
    match options {
        [] => {
            println!("Droid Webcam {VERSION} (Preview)");
            let startup = if startup_enabled() { "on" } else { "off" };
            println!("Check for updates on startup: {startup}");
            println!("  updates check             Check for updates");
            println!("  updates install           Download and install");
            println!("  updates startup on|off    Change automatic checks");
        }
        ["check"] => {
            println!("Checking for updates (installed version {VERSION})…");
            match check()? {
                Some(release) => println!(
                    "Droid Webcam {} is available. Run ‘updates install’ to download and install it.",
                    release.tag
                ),
                None => println!("Droid Webcam {VERSION} is up to date."),
            }
        }
        ["startup", setting @ ("on" | "off")] => {
            let directory = config_directory()?;
            let marker = directory.join(DISABLED);
            if *setting == "off" {
                fs::create_dir_all(directory)?;
                if let Err(error) = OpenOptions::new().write(true).create_new(true).open(marker)
                    && error.kind() != ErrorKind::AlreadyExists
                {
                    return Err(error.into());
                }
            } else if let Err(error) = fs::remove_file(marker)
                && error.kind() != ErrorKind::NotFound
            {
                return Err(error.into());
            }
            println!("Check for updates on startup: {setting}");
        }
        _ => return Err("unknown updates option; run ‘updates’ to view available options".into()),
    }
    Ok(())
}

pub(super) fn startup_check() {
    if startup_enabled() {
        let _ = std::thread::Builder::new()
            .name("update-check".into())
            .spawn(|| {
                if let Ok(Some(release)) = check() {
                    eprintln!("Droid Webcam {} is available. See ‘updates’.", release.tag);
                }
            });
    }
}

fn config_directory() -> Result<PathBuf> {
    if let Some(directory) =
        env::var_os("DROID_WEBCAM_CONFIG_DIR").filter(|value| !value.is_empty())
    {
        return Ok(directory.into());
    }
    #[cfg(windows)]
    let base = env::var_os("LOCALAPPDATA").map(PathBuf::from);
    #[cfg(not(windows))]
    let base = env::var_os("XDG_CONFIG_HOME")
        .map(PathBuf::from)
        .filter(|path| path.is_absolute())
        .or_else(|| env::var_os("HOME").map(|home| PathBuf::from(home).join(".config")));
    Ok(base
        .ok_or("could not find the user config directory")?
        .join("droid-webcam"))
}

fn startup_enabled() -> bool {
    config_directory().is_ok_and(|directory| !directory.join(DISABLED).exists())
}

fn agent(timeout: Duration) -> ureq::Agent {
    ureq::Agent::config_builder()
        .https_only(true)
        .timeout_global(Some(timeout))
        .build()
        .into()
}

fn check() -> Result<Option<Update>> {
    let releases: Vec<Release> = agent(Duration::from_secs(8))
        .get(format!(
            "https://api.github.com/repos/{REPO}/releases?per_page=30"
        ))
        .header("User-Agent", "Droid-Webcam")
        .header("Accept", "application/vnd.github+json")
        .call()
        .map_err(|error| format!("could not check GitHub for updates: {error}"))?
        .body_mut()
        .with_config()
        .limit(2 * 1024 * 1024)
        .read_json()
        .map_err(|error| format!("could not read GitHub releases: {error}"))?;

    let installed = version(VERSION).expect("host version must contain three numeric components");
    let update = select_release(releases, installed);
    if let Some(update) = &update {
        asset_digest(&update.asset)?;
    }
    Ok(update)
}

fn version(text: &str) -> Option<[u32; 3]> {
    let mut parts = text.split('.');
    let number = |part: &str| {
        if part.is_empty() || !part.bytes().all(|byte| byte.is_ascii_digit()) {
            return None;
        }
        part.parse::<u32>().ok()
    };
    let parsed = [
        number(parts.next()?)?,
        number(parts.next()?)?,
        number(parts.next()?)?,
    ];
    parts.next().is_none().then_some(parsed)
}

fn asset_name(tag: &str) -> Option<String> {
    if cfg!(all(windows, target_arch = "x86_64")) {
        return Some(format!("DroidWebcam-{tag}.exe"));
    }
    if cfg!(all(target_os = "linux", target_arch = "x86_64")) {
        return Some(format!("droid-webcam-{tag}-linux-x86_64"));
    }
    None
}

fn select_release(releases: Vec<Release>, installed: [u32; 3]) -> Option<Update> {
    releases
        .into_iter()
        .filter_map(|release| {
            let tag = release.tag_name;
            let newer = version(tag.strip_prefix('v')?)?;
            if release.draft || newer <= installed {
                return None;
            }
            let expected = asset_name(&tag)?;
            let asset = release
                .assets
                .into_iter()
                .find(|asset| asset.name == expected && asset.state == "uploaded")?;
            Some((newer, Update { tag, asset }))
        })
        .max_by_key(|(newer, _)| *newer)
        .map(|(_, release)| release)
}

fn asset_digest(asset: &Asset) -> Result<Vec<u8>> {
    if asset.size == 0 || asset.size > MAX_ASSET {
        return Err("the update has an invalid download size".into());
    }
    match asset
        .digest
        .as_deref()
        .and_then(|value| value.strip_prefix("sha256:"))
    {
        Some(value) if value.len() == 64 => {
            hex::decode(value).map_err(|_| "the update has an invalid GitHub checksum".into())
        }
        _ => Err("the update has no verifiable GitHub SHA-256 checksum".into()),
    }
}

pub(super) fn install() -> Result<()> {
    let Some(update) = check()? else {
        println!("Droid Webcam {VERSION} is up to date.");
        return Ok(());
    };
    let expected = asset_digest(&update.asset)?;
    let executable = env::current_exe()?.canonicalize()?;
    let directory = executable
        .parent()
        .ok_or("could not find the host installation directory")?;
    let timestamp = SystemTime::now().duration_since(UNIX_EPOCH)?.as_nanos();
    let candidate = directory.join(format!(
        ".droid-webcam-update-{}-{timestamp}",
        std::process::id()
    ));
    let mut file = OpenOptions::new()
        .create_new(true)
        .write(true)
        .open(&candidate)
        .map_err(|error| {
            format!(
                "could not stage the update in {}: {error}",
                directory.display()
            )
        })?;
    let staged = Staged(candidate);
    let result = download(&update, &expected, &mut file);
    drop(file);
    result?;
    println!("Verified the SHA-256 checksum. Installing…");
    let installed = place(&staged.0, &executable, &update.asset.name)?;
    println!(
        "Installed Droid Webcam {}. Start the new host from {}.",
        update.tag,
        installed.display()
    );
    #[cfg(windows)]
    println!(
        "If you use the virtual camera, refresh its registered source as described in the README."
    );
    Ok(())
}

struct Staged(PathBuf);

impl Drop for Staged {
    fn drop(&mut self) {
        let _ = fs::remove_file(&self.0);
    }
}

fn download(update: &Update, expected: &[u8], file: &mut File) -> Result<()> {
    println!(
        "Downloading {} ({} bytes)…",
        update.asset.name, update.asset.size
    );
    let mut response = agent(Duration::from_secs(120))
        .get(format!(
            "https://github.com/{REPO}/releases/download/{}/{}",
            update.tag, update.asset.name
        ))
        .header("User-Agent", "Droid-Webcam")
        .call()?;
    let mut reader = response
        .body_mut()
        .with_config()
        .limit(update.asset.size + 1)
        .reader();
    copy_verified(&mut reader, file, update.asset.size, expected)?;
    file.sync_all()?;
    Ok(())
}

fn copy_verified(
    reader: &mut impl Read,
    destination: &mut impl Write,
    expected_size: u64,
    expected_digest: &[u8],
) -> Result<()> {
    let mut hash = Context::new(&SHA256);
    let mut buffer = [0; 32 * 1024];
    let mut size = 0;
    let mut next = 25;
    loop {
        let count = reader.read(&mut buffer)?;
        if count == 0 {
            break;
        }
        size += count as u64;
        if size > expected_size {
            return Err("the update exceeded its expected size".into());
        }
        hash.update(&buffer[..count]);
        destination.write_all(&buffer[..count])?;
        let percent = size * 100 / expected_size;
        if percent >= next || percent == 100 {
            println!("Download: {percent}%");
            next = (percent / 25 + 1) * 25;
        }
    }
    if size != expected_size || hash.finish().as_ref() != expected_digest {
        return Err("the update failed its integrity check".into());
    }
    Ok(())
}

#[cfg(windows)]
fn place(source: &Path, executable: &Path, name: &str) -> Result<PathBuf> {
    use windows::{Win32::Storage::FileSystem::MoveFileW, core::HSTRING};
    let destination = executable.with_file_name(name);
    let from = HSTRING::from(source.as_os_str());
    let to = HSTRING::from(destination.as_os_str());
    // SAFETY: both HSTRINGs own valid, null-terminated paths. MoveFileW will
    // leave an existing destination intact.
    unsafe { MoveFileW(&from, &to) }
        .map_err(|error| format!("could not install {}: {error}", destination.display()))?;
    Ok(destination)
}

#[cfg(not(windows))]
fn place(source: &Path, executable: &Path, _name: &str) -> Result<PathBuf> {
    fs::set_permissions(source, fs::metadata(executable)?.permissions())?;
    fs::rename(source, executable)?;
    Ok(executable.to_owned())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn compares_releases_numerically_and_requires_the_portable_asset() {
        fn release(tag: &str, draft: bool, portable: bool) -> Release {
            Release {
                tag_name: tag.into(),
                draft,
                assets: vec![Asset {
                    name: if portable {
                        asset_name(tag).unwrap()
                    } else {
                        "source.zip".into()
                    },
                    state: "uploaded".into(),
                    size: 10,
                    digest: Some(format!("sha256:{}", "ab".repeat(32))),
                }],
            }
        }
        if asset_name("v0.3.0").is_none() {
            return;
        }
        let update = select_release(
            vec![
                release("v0.10.0", false, true),
                release("v0.3.0", false, true),
                release("v0.11.0", false, false),
                release("v0.12.0", true, true),
            ],
            [0, 2, 0],
        )
        .unwrap();
        assert_eq!(update.tag, "v0.10.0");
        assert_eq!(asset_digest(&update.asset).unwrap(), [0xab; 32]);
    }

    #[test]
    fn refuses_truncated_oversized_and_modified_downloads() {
        let original = b"portable fixture";
        let digest = ring::digest::digest(&SHA256, original);
        let length = original.len() as u64;
        let mut verified = Vec::new();
        copy_verified(&mut &original[..], &mut verified, length, digest.as_ref()).unwrap();
        assert_eq!(verified, original);

        for invalid in [
            b"portable".as_slice(),
            b"portable fixture!",
            b"portable FIXTURE",
        ] {
            assert!(
                copy_verified(
                    &mut &invalid[..],
                    &mut std::io::sink(),
                    length,
                    digest.as_ref()
                )
                .is_err()
            );
        }
    }
}
