#!/usr/bin/env python3
"""Audit an AGP merged manifest, apkanalyzer XML or bundletool manifest dump."""
import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID = "{http://schemas.android.com/apk/res/android}"
LAUNCHER = "app.pwhs.universalinstaller.MainActivity"
INSTALL_RECEIVER = "ru.solrudev.ackpine.impl.installer.receiver.PackageInstallerStatusReceiver"
INSTALL_CONFIRMATION = (
    "ru.solrudev.ackpine.impl.installer.activity.SessionBasedInstallConfirmationActivity"
)
DEVICE_PROVIDER = "app.pwhs.universalinstaller.state.DevicePackageProvider"
INSTALLED_APK_PROVIDER = "app.pwhs.universalinstaller.state.InstalledApkProvider"
PRIVATE_COMPONENTS = {
    ("activity", INSTALL_CONFIRMATION),
    ("receiver", INSTALL_RECEIVER),
    ("provider", "androidx.startup.InitializationProvider"),
    ("service", "androidx.room.MultiInstanceInvalidationService"),
}
def android(name):
    return ANDROID + name


def audit(root, expected_package, expected_min_sdk=22, analytics="off", device_access=False):
    problems = []
    package = root.get("package")
    if not package or (expected_package and package != expected_package):
        problems.append(f"unexpected package: {package!r}")

    sdk = root.find("uses-sdk")
    if sdk is None or sdk.get(android("minSdkVersion")) != str(expected_min_sdk):
        problems.append(f"minimum SDK differs from {expected_min_sdk}")
    if sdk is None or int(sdk.get(android("targetSdkVersion"), "0")) < 36:
        problems.append("target SDK is below 36")

    private_permission = f"{package}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    install_permission = "android.permission.REQUEST_INSTALL_PACKAGES"
    uninstall_permission = "android.permission.REQUEST_DELETE_PACKAGES"
    marker = root.find("application/meta-data[@%s='com.pureapps.installer.PLAUSIBLE_ENABLED_BUILD']" % android("name"))
    configured = marker is not None and marker.get(android("value")) == "true"
    if marker is not None and not configured:
        problems.append("invalid Plausible build marker")
    if configured != (analytics == "on"):
        problems.append(f"analytics configuration differs from expected mode: {analytics}")
    internet = "android.permission.INTERNET"
    allowed = {install_permission, uninstall_permission, private_permission, internet}
    declarations = {
        element.get(android("name")): element
        for element in root
        if element.tag.startswith("uses-permission")
    }
    permissions = declarations.keys()
    device_permissions = {"android.permission.MANAGE_EXTERNAL_STORAGE", "android.permission.READ_EXTERNAL_STORAGE"}
    if device_access:
        allowed |= device_permissions
        if not device_permissions <= permissions:
            problems.append("device scanning permissions are missing")
        elif declarations["android.permission.READ_EXTERNAL_STORAGE"].get(android("maxSdkVersion")) != "30":
            problems.append("storage permission must include Android 11 for TV settings and end there")
    if not {install_permission, uninstall_permission} <= permissions or not permissions <= allowed:
        problems.append(f"unexpected permissions: {sorted(permissions - allowed)}")
    if internet not in permissions:
        problems.append("Internet permission is required for the in-app Terms of Service")
    for permission in root.findall("permission"):
        if (permission.get(android("name")) != private_permission or
                permission.get(android("protectionLevel")) not in {"signature", "0x00000002", "0x2"}):
            problems.append("unexpected custom permission declaration")
    for feature in root.findall("uses-feature"):
        if feature.get(android("required"), "true") != "false":
            problems.append(f"required device feature: {feature.get(android('name'))}")

    queries = root.findall("queries")
    intents = list(queries[0]) if len(queries) == 1 else []
    signatures = [
        {node.tag: node.attrib for node in intent}
        for intent in intents
        if intent.tag == "intent" and len(intent) == 2
    ]
    required_queries = [
        {"action": {android("name"): "android.intent.action.MAIN"},
         "category": {android("name"): "android.intent.category.LAUNCHER"}},
        {"action": {android("name"): "android.intent.action.DELETE"},
         "data": {android("scheme"): "package"}},
    ]
    tv_enabled = root.find("uses-feature[@%s='android.software.leanback']" % android("name")) is not None
    if tv_enabled:
        required_queries.append({"action": {android("name"): "android.intent.action.MAIN"},
                                 "category": {android("name"): "android.intent.category.LEANBACK_LAUNCHER"}})
    if len(intents) != len(required_queries) or any(query not in signatures for query in required_queries):
        problems.append("package visibility queries must be scoped to phone/TV launcher apps and Android's uninstall intent")

    app = root.find("application")
    if app is None:
        return problems + ["no application element"]
    if app.get(android("allowBackup")) != "false":
        problems.append("backup enabled")
    if app.get(android("usesCleartextTraffic")) != "false":
        problems.append("cleartext traffic allowed")

    if (app.get(android("requestLegacyExternalStorage")) == "true") != device_access:
        problems.append("legacy external storage does not match the build variant")

    seen = set()
    for component in app:
        if component.tag not in {"activity", "activity-alias", "service", "receiver", "provider"}:
            continue
        name = component.get(android("name"))
        key = (component.tag, name)
        seen.add(key)
        if key == ("activity", LAUNCHER):
            if component.get(android("exported")) != "true":
                problems.append("launcher is not exported")
        elif key == ("provider", DEVICE_PROVIDER) and device_access:
            if (component.get(android("exported")) != "false" or
                    component.get(android("grantUriPermissions")) != "true" or
                    component.get(android("authorities")) != f"{package}.device-packages"):
                problems.append("unexpected device package provider configuration")
            continue
        elif key == ("provider", "androidx.core.content.FileProvider"):
            if (component.get(android("exported")) != "false" or
                    component.get(android("grantUriPermissions")) != "true" or
                    component.get(android("authorities")) != f"{package}.received"):
                problems.append("unexpected received file provider configuration")
            continue
        elif key == ("provider", INSTALLED_APK_PROVIDER):
            if (component.get(android("exported")) != "false" or
                    component.get(android("grantUriPermissions")) != "true" or
                    component.get(android("authorities")) != f"{package}.installed-apks"):
                problems.append("unexpected installed APK provider configuration")
            continue
        elif key not in PRIVATE_COMPONENTS or component.get(android("exported")) != "false":
            problems.append(f"unexpected component: {key}")
        if component.tag == "provider" and component.get(android("authorities")) != f"{package}.androidx-startup":
            problems.append("unexpected provider authority")
    for required in {("activity", LAUNCHER), ("activity", INSTALL_CONFIRMATION), ("receiver", INSTALL_RECEIVER)}:
        if required not in seen:
            problems.append(f"missing component: {required}")

    if device_access and ("provider", DEVICE_PROVIDER) not in seen:
        problems.append("device package provider is missing")
    if ("provider", INSTALLED_APK_PROVIDER) not in seen:
        problems.append("installed APK provider is missing")

    entry = next((node for node in app.findall("activity") if node.get(android("name")) == LAUNCHER), None)
    if entry is not None:
        allowed_actions = {"android.intent.action.MAIN", "android.intent.action.VIEW", "android.intent.action.SEND"}
        package_mimes = {
            "application/vnd.android.package-archive", "application/xapk-package-archive",
            "application/x-xapk", "application/apks", "application/vnd.apkm",
        }
        download_mimes = {"application/octet-stream", "application/zip", "application/x-zip-compressed"}
        for intent_filter in entry.findall("intent-filter"):
            actions = {action.get(android("name")) for action in intent_filter.findall("action")}
            if len(actions) != 1 or not actions <= allowed_actions:
                problems.append(f"unexpected entry action: {actions}")
            data_elements = intent_filter.findall("data")
            schemes = {data.get(android("scheme")) for data in data_elements} - {None}
            allowed_mimes = package_mimes
            if actions == {"android.intent.action.VIEW"} and schemes == {"content"}:
                allowed_mimes = package_mimes | download_mimes
            for data in data_elements:
                scheme = data.get(android("scheme"))
                mime = data.get(android("mimeType"))
                if scheme not in {None, "content"} or mime not in {None, *allowed_mimes}:
                    problems.append("entry exposes an unexpected MIME or scheme")
    return problems


def read_manifest(path):
    # Build tools emit UTF-8 XML and never require entity definitions or a DTD.
    with path.open("rb") as stream:
        data = stream.read(4 * 1024 * 1024 + 1)
    if len(data) > 4 * 1024 * 1024:
        raise ValueError("Manifest exceeds 4 MiB")
    text = data.decode("utf-8-sig")
    if "<!DOCTYPE" in text or "<!ENTITY" in text or "\x00" in text:
        raise ValueError("Invalid manifest declaration")
    return ET.fromstring(text)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("--package")
    parser.add_argument("--analytics", choices=("off", "on"), default="off",
                        help="expected optional analytics surface (default: off)")
    parser.add_argument("--min-sdk", type=int, default=22, help="expected minimum SDK for the inspected variant")
    parser.add_argument("--device-access", action="store_true", help="expect the direct-download storage permissions")
    args = parser.parse_args()
    problems = audit(
        read_manifest(args.manifest), args.package, args.min_sdk,
        analytics=args.analytics, device_access=args.device_access,
    )
    if problems:
        for problem in problems:
            print(problem, file=sys.stderr)
        return 1
    print(f"Manifest allowlist passed for {args.manifest}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
