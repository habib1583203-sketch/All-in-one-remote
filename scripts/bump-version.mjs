#!/usr/bin/env node
/**
 * Zero-dependency semantic version bumper for ALL IN ONE REMOTE.
 * Usage: node scripts/bump-version.mjs <patch|minor|major> [--dry-run]
 * Guarantees Android versionCode is strictly monotonically increasing.
 */
import fs from "node:fs";
import path from "node:path";

const args = process.argv.slice(2);
const bumpType = args[0];
const dryRun = args.includes("--dry-run");

if (!["patch", "minor", "major"].includes(bumpType)) {
  console.error("Usage: node scripts/bump-version.mjs <patch|minor|major> [--dry-run]");
  process.exit(1);
}

const root = process.cwd();
const versionPath = path.join(root, "VERSION.json");
const current = JSON.parse(fs.readFileSync(versionPath, "utf8"));

const parts = String(current.version).split(".").map(Number);
if (parts.length !== 3 || parts.some((n) => !Number.isInteger(n) || n < 0)) {
  throw new Error(`Invalid semver in VERSION.json: ${current.version}`);
}

let [major, minor, patch] = parts;
if (bumpType === "major") {
  major += 1;
  minor = 0;
  patch = 0;
} else if (bumpType === "minor") {
  minor += 1;
  patch = 0;
} else {
  patch += 1;
}

const nextVersion = `${major}.${minor}.${patch}`;
const nextAndroidCode = Number(current.androidVersionCode) + 1;
const nextCompanionCode = Number(current.companionVersionCode) + 1;

const nextMeta = {
  ...current,
  version: nextVersion,
  androidVersionCode: nextAndroidCode,
  companionVersionCode: nextCompanionCode,
  windowsVersion: nextVersion,
  webVersion: nextVersion
};

console.log(`Version bump (${bumpType}${dryRun ? ", dry-run" : ""}):`);
console.log(`  version: ${current.version} -> ${nextVersion}`);
console.log(`  androidVersionCode: ${current.androidVersionCode} -> ${nextAndroidCode}`);
console.log(`  companionVersionCode: ${current.companionVersionCode} -> ${nextCompanionCode}`);

if (dryRun) {
  process.exit(0);
}

// 1. Update VERSION.json
fs.writeFileSync(versionPath, JSON.stringify(nextMeta, null, 2) + "\n", "utf8");

// 2. Update app/build.gradle.kts (versionCode & versionName only — never touches signingConfigs)
const appGradlePath = path.join(root, "app/build.gradle.kts");
let appGradle = fs.readFileSync(appGradlePath, "utf8");
appGradle = appGradle
  .replace(/versionCode\s*=\s*\d+/, `versionCode = ${nextAndroidCode}`)
  .replace(/versionName\s*=\s*"[^"]+"/, `versionName = "${nextVersion}"`);
fs.writeFileSync(appGradlePath, appGradle, "utf8");

// 3. Update android-companion/build.gradle.kts
const compGradlePath = path.join(root, "android-companion/build.gradle.kts");
let compGradle = fs.readFileSync(compGradlePath, "utf8");
compGradle = compGradle
  .replace(/versionCode\s*=\s*\d+/, `versionCode = ${nextCompanionCode}`)
  .replace(/versionName\s*=\s*"[^"]+"/, `versionName = "${nextVersion}"`);
fs.writeFileSync(compGradlePath, compGradle, "utf8");

// 4. Update web-dashboard/package.json
const webPkgPath = path.join(root, "web-dashboard/package.json");
const webPkg = JSON.parse(fs.readFileSync(webPkgPath, "utf8"));
webPkg.version = nextVersion;
fs.writeFileSync(webPkgPath, JSON.stringify(webPkg, null, 2) + "\n", "utf8");

console.log("Updated VERSION.json, app/build.gradle.kts, android-companion/build.gradle.kts, and web-dashboard/package.json.");
