import { existsSync, mkdirSync, readFileSync } from "node:fs";
import { dirname, join, resolve } from "node:path";

// Run with Bun. The Android build consumes the resulting arm64-v8a library.
const root = resolve(import.meta.dir, "..");
const source = "cpp/TideKernel.cpp";
const output = "app/src/main/jniLibs/arm64-v8a/libtide90.so";
const ndk = process.env.ANDROID_NDK_HOME;
if (!ndk) throw new Error("Set ANDROID_NDK_HOME to your Android NDK r27c directory.");

const host = new Map([
  ["darwin", "darwin-x86_64"],
  ["linux", "linux-x86_64"],
  ["win32", "windows-x86_64"],
]).get(process.platform);
if (!host) throw new Error("Unsupported NDK host: " + process.platform);

const compiler = resolve(ndk, "toolchains", "llvm", "prebuilt", host, "bin",
  process.platform === "win32" ? "clang++.exe" : "clang++");
if (!existsSync(compiler)) throw new Error("Missing NDK compiler: " + compiler);
const properties = readFileSync(resolve(ndk, "source.properties"), "utf8");
const revision = properties.match(/^Pkg\.Revision\s*=\s*([^\s]+)/m)?.[1];
if (revision !== "27.2.12479018") {
  console.warn("NDK r27c (27.2.12479018) was used for the reference build. Other revisions may differ.");
}

mkdirSync(dirname(join(root, output)), { recursive: true });
const build = Bun.spawnSync([
  compiler, "--target=aarch64-linux-android35", "-O3", "-ffast-math",
  "-std=c++17", "-fno-exceptions", "-fno-rtti", "-fvisibility=hidden",
  "-fPIC", "-shared", "-static-libstdc++", "-Wl,-z,max-page-size=16384",
  "-Wl,--no-undefined", "-Wl,-soname,libtide90.so", source, "-o", output, "-lm",
], { cwd: root, stdout: "inherit", stderr: "inherit" });
if (!build.success) process.exit(build.exitCode || 1);
console.log(Bun.CryptoHasher.hash("sha256", readFileSync(join(root, output)), "hex"), output);
