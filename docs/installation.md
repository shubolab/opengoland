# 安装 open Goland

在 [GitHub Releases](https://github.com/vibecodingworks/opengoland/releases) 下载对应系统和处理器的安装包。每个版本提供的架构以资产列表为准。源码压缩包不是安装程序。

| 系统 | 安装包 | 安装方式 |
| --- | --- | --- |
| macOS，Apple silicon | `open-Goland-版本-macos-arm64.dmg` | 打开镜像，将 `open Goland.app` 拖到 Applications，然后打开应用 |
| macOS，Intel | `open-Goland-版本-macos-x64.dmg` | 打开镜像，将 `open Goland.app` 拖到 Applications，然后打开应用 |
| Windows x64 | `open-Goland-版本-windows-x64-setup.exe` | 运行安装程序，完成向导，从开始菜单启动 |

在 macOS 菜单 ** > 关于本机** 查看处理器。显示 Apple 芯片时选 arm64，显示 Intel 处理器时选 x64（Go 工具称 `darwin/amd64`）。

安装前可比对同一版本 `SHA256SUMS` 里对应文件的摘要。macOS 用 `shasum -a 256`，Windows PowerShell 用 `Get-FileHash -Algorithm SHA256`，命令后跟下载的文件路径。

当前安装包包含 JVM、Go 1.26.10 SDK、gopls 0.24.0，以及基于 Delve 1.27.2 的补丁构建。
基本 Go 编辑、构建和测试无需另装 Java、Go 或语言服务工具。
新项目默认使用内置工具；在 Settings > Go 中明确选择的 SDK 和工具路径优先。
Git、GitHub 和私有仓库保留各自的开发凭据认证。
IDE 本身不要求账号，没有计费、订阅、试用倒计时或付费功能门槛。

第一次启动后，点击欢迎页 **New Project**，选择项目位置和 module path，
即可创建带示例与测试的 Go 项目。已有项目使用 **Open** 或 **Clone Repository**。
新建项目和 **Settings > Go** 使用同一个 SDK 选择器：可以使用内置 SDK、
通过 **Add local…（添加本地 SDK）** 选择已安装的 Go 目录，或通过 **Download…（下载）**
下载当前稳定版本。下载会验证大小、SHA-256 和 SDK 本身；完成后自动选中。
在向导中设置的 SDK 和环境变量随项目保存，正常退出后重新打开会恢复这些设置。

当前是预览版本，完整 GoLand 功能对齐仍在进行，详见
[验收矩阵](reference/acceptance-matrix.json)。macOS 包采用临时签名，尚未公证；
Windows 安装器尚未使用发行者证书签名。安装时系统可能要求对该应用进行确认。

如果 macOS 因应用尚未公证而阻止首次启动，请先确认安装包来自本仓库的 Release 且 SHA-256 一致。尝试打开应用后，前往 **系统设置 > 隐私与安全性**，如果出现 **仍要打开**，可为该应用单独确认。[Apple 的安装说明](https://support.apple.com/zh-cn/102445)

macOS 调试当前使用 Apple 的 `debugserver`，需要安装 Command Line Tools 或 Xcode。
纯 Go 构建、测试和语言服务使用内置 Go SDK。包含 cgo 或外部依赖的项目，仍需其自身的
C 工具链、依赖源及访问凭据。
测试调试会先用所选 SDK 准备并检查 `test2json`；外部 SDK 的首次准备可能较慢。
当前 macOS 候选包已验证添加本地 SDK 的原生目录选择、版本校验、保存、重启恢复、实际测试和切回内置 SDK；
不同 SDK 版本与 Windows 仍需验收。准备任务的原生取消按钮尚未完成桌面验收。
标准暂停与首次源码定位已有修复和原生记录，本版也修正了一个 Apple silicon
系统调用栈变量问题。具体平台、构建版本与验证范围见
[公开安装副本验证](verification/debug-session-public-v5-native.json)和
[调试器验证记录](verification/debug-session-controls.md)；完整功能对齐仍未完成。

每个版本同时发布 `.exe`、`.dmg`、`SHA256SUMS` 和构建验证记录。
自动发布流程要求 Windows x64、macOS arm64 和 macOS x64 的构建及安装检查成功。
安装包、校验值和验证记录上传完整后，Release 才会公开；已公开版本的安装包不覆盖更新，
后续修改使用新版本号。

Windows 启动子进程仍受系统工作目录长度限制；项目根目录超过 `MAX_PATH` 时，
可能出现 `CreateProcess 267`。当前尚未验证任意超长项目路径支持，建议将项目放在较短路径下。
构建测试仅缩短框架重复生成的目录前缀，保留中文、空格、文件内容及相对路径验证。
参见 [Microsoft 的工作目录说明](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-setcurrentdirectory#parameters)。

## macOS CLI

Install **open Goland.app** in `/Applications` or `~/Applications`. If the DMG includes **Install opengoland.command**, double-click it after copying the app. For earlier releases, save [install-cli.sh](../scripts/install-cli.sh) and run it with `sh` as shown below.

将 **open Goland.app** 拖入 `/Applications` 或 `~/Applications`。如果安装镜像里有 **Install opengoland.command**，双击即可安装终端命令。旧版用户可将 [install-cli.sh](../scripts/install-cli.sh) 保存到下载目录后运行以下命令。

```sh
sh "$HOME/Downloads/install-cli.sh"
```

If `~/.local/bin` is missing from `PATH`, add `export PATH="$HOME/.local/bin:$PATH"` to `~/.zshrc` and reopen Terminal.

如果终端找不到命令，将 `export PATH="$HOME/.local/bin:$PATH"` 加入 `~/.zshrc` 并重开终端。

```sh
opengoland .
opengoland "my project"
opengoland --line 12 main.go
```

For a custom location, set `OPENGOLAND_APP` to the absolute path of the app bundle. To remove just the command, delete `~/.local/bin/opengoland`.

自定义安装位置时，把 `OPENGOLAND_APP` 设为应用的完整路径。删除 `~/.local/bin/opengoland` 即可移除命令。原版 `goland` 命令不受影响。

## 插件与中文界面

**Settings > Plugins** 提供原生 Marketplace、已安装插件、从磁盘安装、插件仓库、
代理和普通插件更新。兼容性取决于插件的版本范围、平台接口和依赖；需要其他 IDE 专有
模块的插件不一定能运行。IDE 不要求账号或付费，第三方插件保留自己的许可和账号规则。
内置 Go/LSP 集成组件随整个 open Goland 安装器更新。

简体中文安装方法：

1. 打开 **Help / Tools > 安装简体中文语言包… / Install Chinese Language Pack…**。
2. 选择从 JetBrains 官方获取，或提供匹配的完整官方 IDEA ZIP。
3. 校验后在原生文件窗口选中 **localization-zh.zip**，确认安装，再重新打开 IDE。
4. 使用 **Enable Chinese and Restart**，或在 **Settings > Appearance & Behavior >
   System Settings > Language and Region** 选择简体中文，按提示重启。

当前平台为 **261.26222.65**，旧语言包 **232.322 / 232.*** 不兼容。
不要修改兼容范围强行加载旧包。中文资源由用户主动从官方获取，未捆绑在产品或仓库中；
入口提供来源与条款链接。部分新增 Go 界面仍为英文。具体范围与记录见
[插件与中文验证](verification/plugin-compatibility.md)。
