# FloatClient-nextgen

游戏内聊天：参见 [IRC 服务端部署、客户端配置与验收](IRC.md)。

FloatClient-nextgen 是面向 Minecraft Java 版的客户端辅助模组。项目使用 Architectury 和 Gradle Kotlin DSL，共享代码位于 `common`，Fabric 与 NeoForge 分别构建独立的模组 JAR。

当前版本为 `0.0.3-SNAPSHOT`，仍在开发中。跨版本开发时，请以所在分支的 [版本配置](gradle.properties) 和 [构建脚本](build.gradle.kts) 为准。

## 从源码构建

准备 Git 和 **JDK 25**，将 `JAVA_HOME` 指向 JDK 安装目录。首次构建需要联网下载 Gradle、插件和项目依赖。

```sh
git clone https://github.com/FloatingPointMC/FloatClient-nextgen.git
cd FloatClient-nextgen
```

### 构建产物

**Windows PowerShell**

```powershell
.\gradlew.bat clean build
```

**Linux / macOS**

```sh
chmod +x gradlew
./gradlew clean build
```


## 工程结构

| 路径 | 职责 |
| --- | --- |
| [common](common/) | 两个平台共享的功能模块、事件、界面、配置、Mixin 和资源 |
| [fabric](fabric/) | Fabric 入口、平台依赖、模组元数据和打包配置 |
| [neoforge](neoforge/) | NeoForge 入口、平台依赖、模组元数据和打包配置 |
| [settings.gradle.kts](settings.gradle.kts) | 插件仓库、根工程名称和子项目注册 |
| [build.gradle.kts](build.gradle.kts) | 公共插件、Java 编译选项、依赖仓库和发布配置 |
| [gradle.properties](gradle.properties) | 模组版本、Minecraft 版本、加载器版本及 Gradle JVM 参数 |
| [gradle/wrapper](gradle/wrapper/) | Gradle Wrapper 版本及下载配置 |

通用逻辑放在 `common`。需要调用加载器专属 API 时，将实现留在对应平台模块，避免另一个平台在编译或启动时加载不兼容的类。

## 本地开发

### 导入 IntelliJ IDEA

1. 打开包含 `build.gradle.kts` 的仓库根目录，按 Gradle 工程导入，不要单独打开某个平台模块。
2. 将 **Project SDK** 和 **Gradle JVM** 都设为 JDK 25，Gradle 分发方式选择 Wrapper。
3. 等待 Gradle 同步完成。

### 启动开发客户端

#### 使用 IDEA
在 Gradle 工具窗口运行目标平台的 `runClient` 即可启动客户端。

#### 使用命令

以下命令使用 `./gradlew`，Windows PowerShell 下替换为 `.\gradlew.bat`。每次选择一个平台启动，首次运行还需要下载游戏资源。

```sh
./gradlew :fabric:runClient
./gradlew :neoforge:runClient
```

## 打包与产物

如只需生成目标平台的发布包，可直接运行对应的 `shadowJar` 任务：

```sh
./gradlew :fabric:shadowJar
./gradlew :neoforge:shadowJar
```

当前构建配置下，两个平台的产物分别为：

| 平台 | 可安装的模组 JAR |
| --- | --- |
| Fabric | `fabric/build/libs/nextgen-fabric-0.0.3-SNAPSHOT.jar` |
| NeoForge | `neoforge/build/libs/nextgen-neoforge-0.0.3-SNAPSHOT.jar` |

选择与目标加载器匹配、没有 `-dev` 或 `-sources` 后缀的 JAR。`common` 的产物不能作为独立模组安装。当前工程不使用 `remapJar`，发布包由 `shadowJar` 生成。

更新 Minecraft 或加载器版本时，同步检查 [Fabric 元数据](fabric/src/main/resources/fabric.mod.json) 和 [NeoForge 元数据](neoforge/src/main/resources/META-INF/neoforge.mods.toml) 中的依赖约束，并对两个平台执行完整构建。

## 构建故障排查

| 现象 | 排查方式 |
| --- | --- |
| 提示不支持 `release 25` | 对比 `javac -version`、`./gradlew --version` 和 IDE 的 Gradle JVM。切换 JDK 后运行 `./gradlew --stop` 再重试。 |
| 无法解析依赖或 SNAPSHOT 未更新 | 检查仓库连接和代理设置，确认未开启离线模式，再执行 `./gradlew build --refresh-dependencies`。 |
| Gradle 守护进程异常退出 | 检查可用内存。仓库配置的最大堆为 `16G`，可在用户级 `~/.gradle/gradle.properties` 中覆盖 `org.gradle.jvmargs`。 |
| 只在某个平台构建失败 | 单独运行 `./gradlew :fabric:build --stacktrace --info`，或将 `:fabric:` 替换为 `:neoforge:`，查看首个失败任务和异常原因。 |

## 参与开发

1. 从目标分支创建工作分支，例如 `git switch -c fix/account-layout`。每个变更尽量只解决一个问题。
2. 修改共享代码后执行 `./gradlew clean build`；涉及界面、Mixin 或平台入口时，分别启动受影响的开发客户端验证行为。
3. 提交前运行 `git diff --check` 和 `git status --short`。不要提交运行目录、构建产物、个人配置、账号凭据或未脱敏的日志。
4. 在 Pull Request 中说明变更原因、影响平台、验证命令与结果。涉及界面的改动附上截图；未验证的平台请明确标注。

报告问题时，请提供提交号（`git rev-parse --short HEAD`）、操作系统、JDK、Minecraft 和加载器版本，以及最小复现步骤、预期结果、实际结果和相关日志片段。

## 版权与许可证

Copyright (C) 2026 FloatingPoint-MC

FloatClient-nextgen 是自由软件。依据源码中的许可声明，你可以按照自由软件基金会发布的 **GNU Affero General Public License 第 3 版，或自行选择任何后续版本**（`AGPL-3.0-or-later`）使用、修改和再分发本项目。

- **再分发源码**：保留适用的版权、许可和无担保声明，随附许可证全文。分发修改版时，显著标明修改事实和日期，并按许可证要求授权受其覆盖的作品。
- **分发二进制文件**：分发构建后的 JAR 时，应依照许可证第 6 条，以允许的方式提供该版本的对应源代码，包括构建所需的相关脚本。
- **远程网络交互**：如果你修改了本程序，且修改版支持用户通过网络与其远程交互，应按第 13 条向这些用户显著提供免费获取该修改版对应源代码的途径。
- **无担保与责任限制**：在适用法律允许的范围内，本程序按现状提供，不附带任何明示或默示担保，包括适销性或特定用途适用性的担保。责任限制见第 15、16 条。

以上为许可摘要，完整条款见仓库中的 [LICENSE](LICENSE)。第三方依赖及资源的权利归各自权利人所有，其许可条件以各自的声明为准。