















import { spawn } from 'node:child_process';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, isAbsolute, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const isWin = process.platform === 'win32';
const javaExe = isWin ? 'java.exe' : 'java';
const hasJava = (home) => Boolean(home) && existsSync(join(home, 'bin', javaExe));


function readProps(file) {
  const map = new Map();
  if (!existsSync(file)) return map;
  for (const raw of readFileSync(file, 'utf8').split(/\r?\n/)) {
    const m = /^\s*([^#!=:\s][^=:\s]*)\s*[=:]\s*(.*?)\s*$/.exec(raw);
    if (m) map.set(m[1], m[2].replace(/\\(.)/g, '$1'));
  }
  return map;
}

function nativeDirOf(argv) {
  const cli = argv.map((a) => /^-Pgugaart\.nativeDir=(.+)$/.exec(a)?.[1]).find(Boolean);
  const given = cli || readProps(join(root, 'gradle.properties')).get('gugaart.nativeDir');
  const raw = given || (existsSync(join(root, 'native/gradle/libs.versions.toml')) ? 'native' : 'native');
  return isAbsolute(raw) ? raw : resolve(root, raw);
}

const argv = process.argv.slice(2);
const andStop = argv.includes('--and-stop');
const args = argv.filter((a) => a !== '--and-stop').concat(andStop ? ['--no-daemon'] : []);
const ours = readProps(join(root, 'local.properties'));
const theirs = readProps(join(nativeDirOf(argv), 'local.properties'));

function pickJavaHome() {
  const candidates = [
    ['GUGAART_GRADLE_JAVA_HOME', process.env.GUGAART_GRADLE_JAVA_HOME],
    ['local.properties gradle.java.home', ours.get('gradle.java.home')],
    ['上游 native/local.properties gradle.java.home', theirs.get('gradle.java.home')],
    ['JAVA_HOME（环境变量）', process.env.JAVA_HOME],
  ];
  for (const [source, home] of candidates) {
    if (hasJava(home)) return { javaHome: home, javaSource: source };
    if (home) console.warn(`[gw] ${source} 下没有 bin/${javaExe}：忽略`);
  }
  throw new Error('没有可用的 JDK：在 local.properties 写 gradle.java.home=<JDK 21 路径>，或设 GUGAART_GRADLE_JAVA_HOME');
}

const androidHome = process.env.ANDROID_HOME || ours.get('sdk.dir') || theirs.get('sdk.dir');

if (!androidHome) {
  throw new Error('找不到 Android SDK：设 ANDROID_HOME，或在 local.properties 写 sdk.dir=…');
}

if (androidHome) {
  const file = join(root, 'local.properties');
  const sdkLine = `sdk.dir=${androidHome.replace(/\\/g, '\\\\').replace(/:/g, '\\:')}`;
  const kept = existsSync(file)
    ? readFileSync(file, 'utf8').split(/\r?\n/).filter((l) => l.trim() && !/^\s*sdk\.dir\s*[=:]/.test(l))
    : [];
  const content = `${[sdkLine, ...kept].join('\n')}\n`;
  if (!existsSync(file) || readFileSync(file, 'utf8') !== content) writeFileSync(file, content);
}

const { javaHome, javaSource } = pickJavaHome();
console.log(`[gw] JDK: ${javaHome} (${javaSource})`);
const sep = isWin ? ';' : ':';
const env = {
  ...process.env,
  JAVA_HOME: javaHome,
  ...(androidHome ? { ANDROID_HOME: androidHome, ANDROID_SDK_ROOT: androidHome } : {}),
  PATH: [join(javaHome, 'bin'), ...(androidHome ? [join(androidHome, 'platform-tools')] : []), process.env.PATH ?? ''].join(sep),
};

function run(a) {
  const cmd = isWin ? `"${join(root, 'gradlew.bat')}"` : './gradlew';
  return new Promise((res) => {

    const quoted = isWin ? a.map((x) => (/[\s&|<>^]/.test(x) ? `"${x.replace(/"/g, '\\"')}"` : x)) : a;
    const child = spawn(cmd, quoted, { cwd: root, env, stdio: 'inherit', shell: isWin });
    child.on('exit', (code) => res(code ?? 1));
    child.on('error', (e) => {
      console.error(`[gw] 启动 gradle 失败：${e.message}`);
      res(1);
    });
  });
}

process.exit(args.length ? await run(args) : 0);
