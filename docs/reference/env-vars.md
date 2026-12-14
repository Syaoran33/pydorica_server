# 环境变量

优先级：命令行参数 > 环境变量 > 默认值。解析见 `src/pydorica_server/config.py`，
工具链见 `tools/paths.py`。

## 路径

| 变量 | 默认 | 说明 |
|---|---|---|
| `PYDORICA_DATA_ROOT` | `<repo>/data` | 数据根；`--data-root` 会写入它 |
| `PYDORICA_LOGIN` | `p_login.json` | 登录基线文件名（相对 `login/`） |
| `PYDORICA_STATE` | `<data-root>/state` | 可写目录 |

## 密钥

| 变量 | 默认 | 说明 |
|---|---|---|
| `PYDORICA_AES_KEY` | 空 | 信封密钥，16 字符；优先于 `<data-root>/envelope.key` |

## 合成

| 变量 | 默认 | 说明 |
|---|---|---|
| `PYDORICA_SYNTH` | `1` | B 档读端点合成开关；设为 `0` 时缺归档一律 404 |

## 监听

| 变量 | 默认 | 说明 |
|---|---|---|
| `PYDORICA_PORT` | `14443` | 监听端口 |
| `--host` / `--port` / `--data-root` | — | 命令行参数，优先级最高 |

## 接入形态（URL 带端口 + 主机别名时使用）

| 变量 | 默认 | 说明 |
|---|---|---|
| `PYDORICA_URL_PORT` | 空 | 写进下发 URL 的端口；须与客户端常量、辅助应用环回端口一致 |
| `PYDORICA_CDN_ALIAS` | 空 | CDN metadata 短主机名；与官方名等长 |
| `PYDORICA_CDN_DATA_ALIAS` | 空 | 数据体绝对 URL 的等长别名 |
| `PYDORICA_HOST_LITERAL` | 空 | 环回档：URL 直接写 IP 字面量，用填充路径凑等长 |

## 工具链（仅构建 Android 产物）

| 变量 | 用途 |
|---|---|
| `JAVA_HOME` | JDK：`javac` / `java` / `jarsigner` / `keytool` |
| `ANDROID_JAR` | platform `android.jar` |
| `R8_JAR` | 含 `com.android.tools.r8.D8` 的 jar |
| `AAPT2` | aapt2 可执行文件 |
| `FRAMEWORK_RES` | `framework-res.apk` |
| `KEYSTORE` / `KEY_ALIAS` / `KEYSTORE_PASS_FILE` | 用户签名库；不设时辅助应用构建生成本地 debug 库 |
| `ANDROID_SERIAL` | `--install` 时的目标设备 |

体检：`uv run python tools/doctor.py`。
