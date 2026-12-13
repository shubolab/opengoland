# 本地终端中的 zsh 和 mise

2026-12-13，Intel Mac，macOS 26.7.3，mise 2026.11.14。基线为
`0.1.0-preview.20261212.1`，本次源码基于 `8cffe0b`。

## 观察

已安装版本的终端启动日志记录了 `/bin/zsh --login -i`。Go SDK 的
`bin`、共用的 gopls 和 dlv 目录以及用户的 `go/bin` 后面出现了
`/usr/bin`。传给 `_INTELLIJ_FORCE_PREPEND_PATH` 的值在此结束，末尾没有
`:`。这条日志只说明启动参数。

下表为 REA 7.1.0 的独立伪终端记录。测试使用同一用户的 zsh 启动文件，
通过命令查找和 `--version` 比较结果。集成组使用已安装应用的 zsh
脚本，修正组改变传入脚本的环境。未将终端历史或完整环境写入仓库。

| 条件 | 观察 | REA 证据 ID |
| --- | --- | --- |
| 普通登录 zsh，先在主目录查找命令，再进入禁用 Node 的项目 | Codex 从 Node 24 的 `bin` 切换到无法运行的 mise shim。Claude 仍为 2.1.346 | `ev_dd1aca93fc6e3db9e5acd5d4dec2ae542a0f1fc70ca99e9e543c671c323fe30b` |
| 旧前缀，在上述项目直接启动 | 用户的 `.local/bin` 被拼到 `/usr/bin` 后，Claude 不可见。Codex 仍命中 shim | `ev_51cc610a1a25042f88f488c0796b900bb5f027b43d21833f256b350586e6aa77` |
| 仅修正前缀内容和分隔符，同时在 zsh 启动前加入 SDK | Claude 可见，但首个提示符处的 `go` 仍指向 mise shim | `ev_d5fac0ffbbab9863a306e2065ba164be6abed4a01d33c37dc96865943bf95332` |
| 仅在 zsh 启动文件运行后加入 Go 目录，主目录 | Go 1.26.10 来自应用，Codex 0.172.0 来自 Node 24，Claude 2.1.346 来自 `.local/bin` | `ev_a130a022e23e97c78c732d5ba3877fd9c577a006139bf78ddb259b4594abe44f` |
| 同一修正，进入禁用 Node 的项目 | Go 1.26.10 和 Claude 2.1.346 可用。Codex 仍指向 shim，和普通 zsh 一致 | `ev_e5112043f9e53071e5c862d72fba8f62d5547e83e8d7e6d7f61af6b30f1e3582` |
| 仅本次会话用绝对路径调用 Node 和 Codex，再强制将 shim 目录置顶 | 两次 `codex --version` 均返回 0.172.0 | `ev_2e037bd00a08353714d0bf1198a255eb0e50282e629a95487a830c336aacbd5b` |

### 本地独立应用

本地构建 `0.1.0-SNAPSHOT` 的 Go Workbench JAR SHA-256 为
`eaeb72f4e72a3913a8cf063ecfbc5111ca1140e76fe307eb7b8dc391c776c20a`。
使用隔离配置打开 `fixtures/go-workspace` 的副本。进程内测试程序调用
平台的 Terminal 工具窗口，临时 zsh 钩子在第一个提示符读入命令时
记录查找路径和版本，未在启动参数里预置 Node、Claude 或 Go 工具目录。

1. 示例项目里，路径依次包含应用 SDK、应用工具、用户 `go/bin`、
   `.local/bin`，Node 24 的 `bin` 在 mise shims 之前。实际输出为
   Go 1.26.10、Codex 0.172.0 和 Claude Code 2.1.346。在 `app` 运行
   `go run .` 得到 `Total: 37`，在 `catalog` 运行 `go test -count=1 ./...` 通过。
2. 第二次启动在终端的子 shell 内切换到禁用 Node 的本地项目。
   `go` 和 `claude` 的版本未变，`codex --version` 返回 1。仅在该子 shell
   内用函数显式调用已有的 Node 和 Codex 后，连续两次得到 0.172.0。
   未修改用户的启动文件或项目配置。

两次 REA 进程捕获分别运行 `scripts/verify-product-runtime.py`，确认应用
身份和插件加载。证据 ID 为
`ev_0dd393021fbba8a2784265c4a268cefd4dffba62257f8f7e366e58eab89f89e1`
和 `ev_317cf40829f4898211871f50de1aa5530000178db92186e3e86d81d4d944ffbb`。
第二份记录还核对了两份终端日志的 SHA-256，分别为
`872368c3f762fbf2e8e7185336742f169d784eba08cd57f1351f98bfcf1b0dc5` 和
`dd2cd7417f87cf6d26f76d143a1773edc12879383236ee751c235456c7a0bccf`。
上面的命令输出来自原生终端钩子。

验证完成后已退出测试实例，将 `build/terminal-path-check/open Goland.app`
移到 `build/product/open Goland.app`。该位置原有的 `0.1.0-preview.20261212.1`
打包副本已移除，其产品清单 SHA-256 为
`3fc53f92d48d4926fa74ffc8e7e63c08d9999f599d5580a9d183434788ba4e47`。
同一清单的已安装应用和已验证的 DMG 均保留。

### 回归测试

- `buildPlugin`、`prepareSandbox` 和 `verifyPluginStructure` 通过。
  全量 Kotlin 测试共 1,030 项，17 项终端测试全部通过。首轮有一项调试
  SDK 版本探测超时，两项构建环境读取未得到预期的 JSON 对象。三项失败
  用例与终端、工具链用例一起复测，24 项全部通过。
- Go 引擎竞态测试改为逐包运行以限制负载。方法生成测试
  `TestExplicitAdditionalSDKPackageAndUnrelatedErrorsDoNotYieldPartialEdits`
  超过用例内部的 60 秒时限，单独启用竞态检测复测用时 33.32 秒，通过。
  其余包均通过。两组测试都保留首轮失败记录，未再次完整运行全部用例。

### 公开预览版核验

[预览版 0.1.0-preview.20261213.1](https://github.com/shubolab/opengoland/releases/tag/v0.1.0-preview.20261213.1)
由[发布工作流](https://github.com/shubolab/opengoland/actions/runs/49054957801)
从提交 `0d63a0316022aaebeb70a472de8edbd34ffb4477` 构建。
Windows x64、macOS arm64 和 macOS x64 的发布任务各通过 1,030 项
Kotlin 测试、Go 竞态检查和安装验证。发布后重新下载全部 7 个文件，
通过 `scripts/audit_public_release.py` 核对文件摘要、源码清单、原始测试
结果和安装记录。详见[核验结果](../verification/releases/0.1.0-preview.20261213.1-independent-audit.json)。

两份公开 DMG 均通过本机 `hdiutil verify`。只读挂载后，应用均通过
`codesign --verify --deep --strict`。两者使用临时签名，未公证。
REA 7.1.0 的 `inspect-go-binary` 读取了镜像内的 Go 引擎。两份引擎的
`vcs.revision` 均为上述提交，`vcs.modified=false`。

| 安装包 | 引擎 GOOS/GOARCH | REA 证据 ID |
| --- | --- | --- |
| Intel Mac | `darwin/amd64` | `ev_dcce26985f4981a73aacdac6867c3c3bcf9ae6743c6d43ac61f28e87b1041a6e` |
| Apple silicon Mac | `darwin/arm64` | `ev_b2cdd107f15b3e248ecad403f3ecf454a7e61e6499f669bc7d333a82dae99581` |

## 推断

旧实现从去重后的 PATH 取前四项。gopls 和 dlv 共用目录时，这个截取范围
会包含继承的路径。终端集成直接拼接前缀和用户 PATH，缺少分隔符会破坏
用户 PATH 的首项。新实现直接使用解析出的 Go 工具目录，并在启用 zsh
集成时推迟到启动文件加载后再前置，避免 mise 再次排序时把 SDK 放到
shim 之后。未启用集成时仍在启动前设置 Go 工具路径。

测试项目的 mise 设置显式禁用了 Node。该机的 Codex 由 Node 24 提供，
因此在这个目录里无法直接通过 mise 找到它。IDE 保留项目选择，不改动
用户配置，也不为具体 CLI 指定安装位置。

## 未验证

REA 保留了表中各组的全部原始终端帧，但进程采样不完整，不能据此断言
所有后代进程的状态。交互式终端验证使用本机的独立构建，未在公开安装包
中重复该交互流程。Windows 终端、远程终端、其他 shell 和其他 mise 版本
仍待验证。
