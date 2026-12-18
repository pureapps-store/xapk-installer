#!/usr/bin/env python3
"""Generate harmless, locally signed Android files for installer QA."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile


PACKAGE = "com.example.installer.fixture"
APP_NAME = "Pocket Notes"
MIN_SDK = "24"
TARGET_SDK = "34"
TEST_PASSWORD = "fixture-only"
OBB_NAME = f"main.3.{PACKAGE}.obb"
OBB_PATH = f"Android/obb/{PACKAGE}/{OBB_NAME}"
OBB_CONTENT = b"PureApps Installer benign fixture asset v3\n"


ACTIVITY = """\
package com.example.installer.fixture;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class FixtureActivity extends Activity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        int version;
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (android.content.pm.PackageManager.NameNotFoundException error) {
            throw new AssertionError(error);
        }
        SharedPreferences local = getSharedPreferences("fixture", MODE_PRIVATE);
        int firstVersion = local.getInt("first_version", version);
        local.edit().putInt("first_version", firstVersion).apply();

        String details = "Installed version: " + version + "\\nFirst launch version: " + firstVersion;
        int message = getResources().getIdentifier("fixture_message", "string", getPackageName());
        TextView text = new TextView(this);
        text.setGravity(Gravity.CENTER);
        text.setTextSize(20);
        text.setText(getString(message) + "\\n\\n" + details + "\\n" + expansionState());
        setContentView(text);
    }

    private String expansionState() {
        File asset = new File(getObbDir(), "main.3.com.example.installer.fixture.obb");
        byte[] expected = "PureApps Installer benign fixture asset v3\\n".getBytes(StandardCharsets.UTF_8);
        try (FileInputStream input = new FileInputStream(asset)) {
            for (byte value : expected) {
                if (input.read() != (value & 0xff)) return "Expansion asset: invalid";
            }
            return input.read() == -1 ? "Expansion asset: verified" : "Expansion asset: invalid";
        } catch (IOException | SecurityException error) {
            return "Expansion asset: absent or unreadable";
        }
    }
}
"""


def run(*command):
    subprocess.run([str(value) for value in command], check=True)


def manifest(required_library=False, split_required=False):
    required = 'android:isSplitRequired="true"' if split_required else ""
    library = '<uses-library android:name="com.example.installer.fixture.absent" android:required="true" />' if required_library else ""
    return f"""\
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="{PACKAGE}" {required}>
    <application android:label="{APP_NAME}" android:allowBackup="false"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">
        {library}
        <activity android:name=".FixtureActivity" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
"""


def generate_test_key(path, name):
    run("keytool", "-genkeypair", "-storetype", "PKCS12", "-keystore", path,
        "-storepass", TEST_PASSWORD, "-alias", "fixture", "-keyalg", "RSA", "-keysize",
        "2048", "-validity", "3650", "-dname", f"CN={name},O=Installer QA")


def sign(tools, source, destination, key, working):
    aligned = working / "aligned.apk"
    run(tools / "zipalign", "-f", "4", source, aligned)
    run(tools / "apksigner", "sign", "--ks", key, "--ks-key-alias", "fixture",
        "--ks-pass", f"pass:{TEST_PASSWORD}", "--v4-signing-enabled", "false", "--out",
        destination, aligned)
    run(tools / "apksigner", "verify", "--min-sdk-version", MIN_SDK, destination)


def build_apks(tools, platform, working, output):
    java_source = working / "FixtureActivity.java"
    java_source.write_text(ACTIVITY, encoding="utf-8")
    classes = working / "classes"
    classes.mkdir()
    run("javac", "--release", "8", "-classpath", platform, "-d", classes, java_source)
    dex = working / "dex"
    dex.mkdir()
    run(tools / "d8", "--lib", platform, "--min-api", MIN_SDK, "--output", dex,
        classes / "com/example/installer/fixture/FixtureActivity.class")

    resources = working / "res"
    for config, message in [("values", "Pocket Notes fixture"),
                            ("values-en", "Pocket Notes fixture with English resources"),
                            ("values-ar", "ملاحظات الاختبار")]:
        directory = resources / config
        directory.mkdir(parents=True)
        (directory / "strings.xml").write_text(
            f'<resources><string name="fixture_message">{message}</string></resources>',
            encoding="utf-8",
        )
    compiled = working / "resources.zip"
    run(tools / "aapt2", "compile", "--dir", resources, "-o", compiled)

    primary = working / "primary.p12"
    alternate = working / "alternate.p12"
    generate_test_key(primary, "QA primary signer")
    generate_test_key(alternate, "QA conflicting signer")
    base = working / "unsigned.apk"
    split = working / "unsigned-split.apk"
    arabic_split = working / "unsigned-ar.apk"
    manifest_file = working / "AndroidManifest.xml"
    for version, name in [(1, "pocket-notes.apk"), (2, "pocket-notes-update.apk"),
                          (3, "base.apk"), (4, "requires-library.apk"), (5, "tv-required-base.apk")]:
        manifest_file.write_text(manifest(required_library=version == 4, split_required=version == 5), encoding="utf-8")
        split_args = ["--split", f"{split}:en", "--split", f"{arabic_split}:ar"] if version in (3, 5) else []
        run(tools / "aapt2", "link", "-I", platform, "--manifest", manifest_file,
            "--min-sdk-version", MIN_SDK, "--target-sdk-version", TARGET_SDK,
            "--version-code", version, "--version-name", f"1.{version - 1}", "-o", base,
            *split_args, compiled)
        with ZipFile(base, "a", compression=ZIP_STORED) as archive:
            archive.write(dex / "classes.dex", "classes.dex")
            if version == 3:
                # Android asset names are case-sensitive even on a case-insensitive build host.
                archive.writestr("assets/Help/Logo.txt", b"Uppercase asset")
                archive.writestr("assets/Help/logo.txt", b"Lowercase asset")
        sign(tools, base, output / name, primary, working)
        if version == 2:
            sign(tools, base, output / "pocket-notes-conflicting-signer.apk", alternate, working)
        if version == 3:
            sign(tools, split, output / "split_config.en.apk", primary, working)
            sign(tools, arabic_split, output / "split_config.ar.apk", primary, working)
        if version == 5:
            sign(tools, arabic_split, output / "tv-required-config.ar.apk", primary, working)


def build_archives(output):
    apk_names = ["base.apk", "split_config.en.apk"]
    manifest_data = {
        "xapk_version": 2,
        "package_name": PACKAGE,
        "name": APP_NAME,
        "version_code": "3",
        "version_name": "1.2",
        "min_sdk_version": MIN_SDK,
        "target_sdk_version": TARGET_SDK,
        "total_size": sum((output / name).stat().st_size for name in apk_names),
        "split_apks": [{"file": name, "id": split_id} for name, split_id in
                       zip(apk_names, ["base", "config.en"])],
    }
    # APKS uses the plain split ZIP convention. APKM uses an unencrypted APK set.
    for extension in ["xapk", "apks", "apkm"]:
        with ZipFile(output / f"pocket-notes.{extension}", "w") as bundle:
            for name in apk_names:
                bundle.write(output / name, name)
            if extension == "xapk":
                bundle.writestr("manifest.json", json.dumps(manifest_data), ZIP_DEFLATED)

    expansions = [{"file": OBB_PATH, "install_location": "EXTERNAL_STORAGE", "install_path": OBB_PATH}]
    obb_manifest = {**manifest_data, "expansions": expansions,
                    "total_size": manifest_data["total_size"] + len(OBB_CONTENT)}
    with ZipFile(output / "pocket-notes-with-asset.xapk", "w") as bundle:
        for name in apk_names:
            bundle.write(output / name, name)
        bundle.writestr(OBB_PATH, OBB_CONTENT, ZIP_DEFLATED)
        bundle.writestr("manifest.json", json.dumps(obb_manifest), ZIP_DEFLATED)
    (output / OBB_NAME).write_bytes(OBB_CONTENT)
    with ZipFile(output / "pocket-notes-multilingual.xapk", "w") as bundle:
        for name in [*apk_names, "split_config.ar.apk"]:
            bundle.write(output / name, name)
        arabic_split = {"file": "split_config.ar.apk", "id": "config.ar"}
        bundle.writestr("manifest.json", json.dumps({
            **manifest_data, "split_apks": [*manifest_data["split_apks"], arabic_split],
            "total_size": manifest_data["total_size"] + (output / arabic_split["file"]).stat().st_size,
        }), ZIP_DEFLATED)

    # Required split bundle downloaded for a different language than the TV's current locale.
    with ZipFile(output / "tv-ar-only.xapk", "w") as bundle:
        bundle.write(output / "tv-required-base.apk", "base.apk")
        bundle.write(output / "tv-required-config.ar.apk", "split_config.ar.apk")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Output directory for disposable QA files")
    parser.add_argument("--sdk", type=Path,
                        default=os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT"))
    parser.add_argument("--platform", default="android-34", help="Installed SDK platform directory")
    parser.add_argument("--build-tools", default="37.0.0", help="Installed SDK build tools version")
    args = parser.parse_args()
    if args.sdk is None:
        parser.error("set ANDROID_HOME or supply --sdk")
    tools = args.sdk / "build-tools" / args.build_tools
    platform = args.sdk / "platforms" / args.platform / "android.jar"
    missing = [path for path in [platform, *(tools / tool for tool in
               ["aapt2", "apksigner", "d8", "zipalign"])] if not path.is_file()]
    if missing:
        parser.error("missing SDK files: " + ", ".join(map(str, missing)))
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="installer-fixture-") as temporary:
        build_apks(tools, platform, Path(temporary), output)
        build_archives(output)
    outputs = ["pocket-notes.apk", "pocket-notes-update.apk", "pocket-notes-conflicting-signer.apk",
               "base.apk", "split_config.en.apk", "pocket-notes.xapk", "pocket-notes.apks",
               "pocket-notes.apkm", "pocket-notes-with-asset.xapk", OBB_NAME, "requires-library.apk",
               "split_config.ar.apk", "pocket-notes-multilingual.xapk", "tv-required-base.apk",
               "tv-required-config.ar.apk", "tv-ar-only.xapk"]
    checksums = "".join(f"{hashlib.sha256((output / name).read_bytes()).hexdigest()}  {name}\n"
                        for name in outputs)
    (output / "SHA256SUMS").write_text(checksums, encoding="ascii")
    print(f"Generated {len(outputs)} files in {output}")


if __name__ == "__main__":
    main()
