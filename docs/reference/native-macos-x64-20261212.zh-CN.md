# Intel Mac 安装与运行记录

## 观察

- 版本 `0.1.0-preview.20261212.1`，源码提交 `dd045f87becf57717b2fbf4e009bb7909f4c0a11`。本机系统为 macOS `26.7.3`（`25G342`），处理器为 Intel `x86_64`。
- 本机 DMG 经 `hdiutil verify` 校验并以只读方式挂载。从镜像复制出的应用通过 `codesign --verify --deep --strict`。启动器、JBR、Go 引擎、Go、gopls、Delve 和 `test2json` 均通过 `lipo` 的 `x86_64` 检查。
- REA `inspect-go-binary` 读取 Go 引擎，观察到 Mach-O `amd64`、`GOOS=darwin`、`GOARCH=amd64` 和上述源码提交。安装副本的引擎 SHA-256 与 REA 读取的字节一致。证据 ID 为 `ev_c0be03e2d8aa4a3f5cf8d7eb45cb29ab9ebce5a608626e544b7c7a15da1506ad`。
- 安装副本在隔离目录中打开示例 `go.work`，系统报告了原生项目窗口。运行进程检查确认加载了 Go Workbench 和 LSP4IJ。内置引擎通过 `TestBundledInstalledRuntime` 的未缓存测试。另用同一安装副本提供的 Go 执行示例的 `go run .` 与 `go test -count=1 ./...`，程序输出 `你好，Go 开发者 👋` 和 `Total: 37`，测试通过。
- 本机构建通过 106 项 Python 检查、180 份报告中的 1,029 项 Kotlin 测试以及 349 个 Go 竞态测试通过事件，`go vet` 成功。

本机 DMG 为 `build/release/open-Goland-0.1.0-preview.20261212.1-macos-x64.dmg`（1,018,187,115 字节），SHA-256 为 `30691a9228d6df2caed451de2091e69e93e0e341875ed0722cbbd11556f164e1`。

GitHub CI 生成的 Intel DMG 为 1,012,754,513 字节，SHA-256 为 `5c6e3afbc0ed163e5e2f108be74ef90f25c3c21ecaedd88151d24abf483e22c2`。公开的 Intel、Apple silicon 和 Windows 安装验证归档已下载并核对，三份报告的源码提交和安装包摘要与该版标签及 `SHA256SUMS` 一致。[构建记录](https://github.com/shubolab/opengoland/actions/runs/48986489562) [Release](https://github.com/shubolab/opengoland/releases/tag/v0.1.0-preview.20261212.1)

## 推断

安装副本可以直接在所测 Intel macOS 环境中启动，并用内置 Go 完成该示例的运行和测试。

## 未验证

本次记录未验证 Intel Mac 的交互式编辑、运行按钮、调试或其他 macOS 版本。完整功能对齐仍由验收矩阵跟踪。[验收矩阵](acceptance-matrix.json)
