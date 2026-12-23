# FloatClient IRC

## 部署（单实例）

使用 JDK 25。先将 SanctionManager 同一版本的 `io.github.floatingpointmc:sanctionmanager-core:1.0-SNAPSHOT` 和 `sanctionmanager-api:1.0-SNAPSHOT` 发布到构建用户的 Maven 本地仓库。`irc-server/build.gradle.kts` 限定这两个模块只能从 `mavenLocal()` 解析。本机 FPT 为 `0.1.1`。

```powershell
.\gradlew.bat :irc-server:shadowJar :fabric:shadowJar :neoforge:shadowJar
java -jar irc-server/build/libs/float-irc.jar
```

启动前准备独立的 MariaDB 数据库和专用 Redis。账号和 SanctionManager 处罚表使用同一 MariaDB 数据库，请一起备份和恢复。不要在命令行、游戏聊天或仓库中写入密码。服务端由进程环境注入以下配置；也支持优先级更高的 `-Dfloatserver.<小写后缀>`，例如 `-Dfloatserver.port=8700`。

| 环境变量 | 含义 |
| --- | --- |
| `FLOATSERVER_HOST` / `FLOATSERVER_PORT` | 默认绑定 `0.0.0.0`；端口必填，1–65535 |
| `FLOATSERVER_CERT` / `FLOATSERVER_KEY` | 必填，PEM 证书链和 PKCS#8 私钥文件路径。本机连接同样使用 TLS。私钥文件仅授予服务进程读取权限 |
| `FLOATSERVER_DBURL` | 如 `jdbc:mariadb://127.0.0.1:3306/float_irc`，不在 URL 中携带凭据 |
| `FLOATSERVER_DBUSER` / `FLOATSERVER_DBPASS` | 账号与处罚表需要 CREATE、SELECT、INSERT、UPDATE 权限。升级缺少 `reason` 列的旧处罚表时还需要 ALTER 权限 |
| `FLOATSERVER_REDIS` | 如 `redis://127.0.0.1:6379/0`，使用可信隔离网络或加密隧道，需支持 Lua |
| `FLOATSERVER_WEB_HOST` | 后端管理网页绑定地址，默认 `0.0.0.0`（便于 Docker 端口映射）；仅本机访问可设为 `127.0.0.1` |
| `FLOATSERVER_WEB_PORT` | 后端管理网页端口，默认 `8080`；设为 `-1` 关闭网页监听 |
| `FLOATSERVER_WEB_TOKEN` | 管理网页访问令牌（建议在 Docker 部署时显式设置）。未设置且绑定非回环地址时，启动会自动生成随机令牌并打印在日志中 |

Docker 部署时可将管理网页端口映射至宿主机回环地址（如 `-p 127.0.0.1:8080:8080`）或置于 HTTPS 反向代理后，并配置 `FLOATSERVER_WEB_TOKEN`。网页左侧提供实时日志与命令 Terminal，右侧显示当前已登录在线人数及每个在线用户的 `Username`（不含 IGN）。

仅服务端控制台可执行 `op <账号>` 和 `deop <账号>`，分别授予和撤销 IRC 管理员权限。请使用已注册的 IRC 用户名，大小写不敏感，离线账号也可操作。在线玩家无需重新登录，下一条发言的管理员标记和管理权限立即更新。设置按账号 ID 保存到 MariaDB 的 `irc_operator_overrides` 表，重启后仍生效。服务端启动时只从数据库加载已授权的账号。升级前仅通过环境变量获得权限的账号，需要在控制台执行 `op <账号>` 重新授权。

管理员登录后可使用 `.ban <账号> <秒> <原因>`、`.mute <账号> <秒> <原因>`、`.unban <账号>`、`.unmute <账号>`、`.kick <账号> [原因]`。控制台去掉前导点，另支持 `stop`。封禁和禁言时长 `-1` 表示永久，限时为 1–315360000 秒，不再接受 0。客户端管理每账号每 10 秒最多 5 次，不能对自己执行。踢出仅断开当前连接，允许重登。封禁断开并使会话失效；解封后须重新登录。禁言不影响接收，解除时通知；自然到期在下一次发送或约 5 秒的空闲检查时刷新。

## 游戏端

安装对应平台的 `fabric/build/libs/nextgen-fabric-0.0.3-SNAPSHOT.jar` 或 `neoforge/build/libs/nextgen-neoforge-0.0.3-SNAPSHOT.jar`。默认连接 `fp-irc.icpc.gay:4399`，设置 `FLOAT_IRC_LOCAL=true` 则连接 `127.0.0.1:4399`。可用 `FLOAT_IRC_USERNAME` 预填用户名。登录和注册会打开独立窗口，每次重新输入密码。

客户端仅通过 TLS 1.3 或 1.2 连接，始终校验主机名。远端连接使用游戏 JVM 的信任库。设置 `FLOAT_IRC_LOCAL=true` 后，客户端从 JAR 加载内置的本地 IRC 公钥证书，无需配置证书路径。该证书仅用于回环连接。

本地服务端更换证书时，将新的公钥证书（单个 PEM 格式的 X.509 证书，SAN 包含 `127.0.0.1`）复制到 `irc-client/src/main/resources/irc_pub.pem`，重新构建并分发客户端。私钥仅保存在服务端。

密码框显示掩码，关闭时清空输入缓冲。密码仅随注册或登录请求在加密连接内传输。服务端收到原始密码用于加盐派生，MariaDB 保存派生结果，Redis 中无密码。协议编解码会短暂产生不可擦除的 Java 字符串。请使用独立密码和可信模组，避免记录认证包、转储进程内存或开启敏感参数日志。

从主菜单点击 `IRC`，即可注册、登录、查看连接状态或登出。客户端默认端口 `4399`。进入世界也可使用 `.irc register`、`.irc login`、`.irc 你好`、`.irc logout`。不要附加用户名或密码。`ChatScreenMixin` 在写入历史和原版发送前派发 `ChatEvent`，`CommandRegistry` 统一处理 `command.impl.irc` 命令。进入世界时自动连接 IRC，切换世界保持连接。未登录也能接收实时聊天，登录后才能发言。登出只解除账号绑定，仍可接收消息并在原连接重新登录。断线后在游戏内约 30 秒后以游客身份重连，不自动恢复账号。用户名为 1–64 位 ASCII 字母、数字或下划线，按小写识别；密码为 8–128 个码点，拒绝全空白和控制字符。

## 协议与状态

- 登录和注册在客户端发送请求前检查用户名和密码，服务端仍独立校验。`IRCWebSocket` 在 FPT 解码前限制上行二进制消息为 4096 字节（含 FPT 长度前缀，不含 WebSocket 和 TLS 头），单帧与分片合计均受限。超限断开连接，不进入业务队列。该上限不替代字段校验和频率限制。

- `irc-common`：FPT WebSocket `/fpt`，标识 `FloatClient`，版本 **8**。客户端和服务端须同步升级。消息 ID 按 `IRC.PROTOCOL` 注册顺序分配，枚举按声明顺序编码为 VarInt。不要重排或复用已有序号。
- 认证：`C2SLoginMessage(username, password)`、`C2SRegisterMessage(username, password, email, inviteCode)` 和 `C2SLogoutMessage()`。新注册必填邮箱，校验基本格式并保存，不验证邮箱所有权。邀请码最多 128 字符，缺省传空串而非 null；目前只接收，不兑换、不保存、不授权。注册后需登录。
- 管理：`C2SModMessage(target, duration, reason, type)` 支持 `BAN`、`KICK`、`MUTE`、`UNBAN`、`UNMUTE`。踢出及解除操作的时长固定为 0，无原因时传空串。操作者身份由服务端连接决定。
- `S2CAcceptedMessage(type)` 确认登录、注册、登出、管理操作及解除禁言。`LOGOUT` 表示会话已解除。未登录时发言或执行管理命令会收到 `S2CDeniedMessage` 的 `LOGIN_REQUIRED`，连接保持可用。踢出和账号替换仍使用 `S2CKickMessage` 断开连接。
- 聊天：`C2SChatMessage(inGameName, text)` 的游戏名仅供展示，允许空串或 1–16 位 ASCII 字母、数字、下划线。`S2CChatMessage(userRank, username, playerInGameName, text)` 以服务端账号为准，游戏名不同时在正文前显示 `[游戏名]`。`S2CKeepAliveMessage(id)` 和 `C2SKeepAliveMessage(id)` 在每条连接内从 1 递增，按 VarLong 编码。
- `IRCServer` 每 50 ms 调度一次 tick（目标 20 TPS），每 tick 放行本轮已入队的业务消息，连接内顺序执行。数据库、Redis 与密码计算不在 tick 线程执行。每 20 tick 向所有已连接客户端发送一次心跳，包括未登录连接。`IRCClient` 直接在原连接异步回送同一 `long id`，不通知游戏 UI。服务端只接受该连接尚未确认的编号，忽略重复和超前回复；连续 15 次心跳未获有效确认，在下一次发送前断开。心跳不占业务队列和聊天额度。游客连接没有登录时限。
- `irc-server`：`Storage` 启动建表 `irc_accounts(id BIGINT AUTO_INCREMENT PRIMARY KEY, username VARCHAR(64) UNIQUE, password_hash VARCHAR(512), email VARCHAR(254) NULL)`，原有账号邮箱留空，不影响登录。HikariCP 池 1–8，取连接超时 3 秒。`Auth` 使用 PBKDF2-HMAC-SHA256、600000 轮、每账号独立 16 字节盐和 32 字节结果，版本、轮数及 Base64 盐和摘要用 `$` 分隔。唯一键处理并发注册冲突。
- `Sessions` 将登录绑定到当前连接。`irc:session:<id>` 保存随机 256 位令牌的 SHA-256 摘要（URL-safe Base64，无填充），原令牌只留在服务端连接对象中。会话校验在业务请求和空闲约 5 秒时执行。Lua 在摘要匹配且剩余时间不超过 30 秒时将租约续至 60 秒。新登录覆盖旧令牌，旧连接只能删除自己的租约。
- 服务端检测到断线或心跳超时后立即移除在线路由，工作线程清理 Redis。主动登出撤销 Redis 租约并清空连接上的账号信息。重连须重新登录。进程崩溃或 Redis 暂不可用时，未能清理的租约在最后一次签发或续期后最多保留 60 秒，无法用于恢复登录。上线时旧版残留键仍按原 TTL 过期，重新登录会覆盖它们。
- `irc:rate:<桶摘要>` 为 Lua 固定窗口整数计数器。每 IP 认证 20 次/分钟、注册 5 次/10 分钟，每用户名认证 8 次/分钟；注册同时计入认证。每账号发言 5 条/10 秒，1–256 码点，拒绝全空白、控制、格式及换行字符。限流在账号查询前执行，不缓存密码或不存在的账号。
- `ServerMessageHandler` 最多接受 512 个连接，每连接待处理 16 条、待发送 64 条。广播发送给所有活跃连接，包括游客和刚登出的玩家，不提供离线补发。
- 通过校验的发言会在控制台显示一次，并以 UTF-8 写入 `logs/latest.log`，按日期和启动周期归档为 `logs/*.log.gz`。日志包含 IRC 账号、管理员标记、与账号不同的游戏名和聊天正文。拒绝的发言和认证凭据不会写入聊天日志。请限制日志访问权限，并将终端设为 UTF-8。

## 制裁持久化与缓存

SanctionManager 使用内置 MariaDB 适配器和内存缓存，复用账号库的连接参数，自行管理连接池和表结构。请使用包含 MariaDB 整数显示宽度兼容及 `reason` 列修复的本地快照。IRC 只通过公开 API 操作 `irc_ban` 和 `irc_mute`，Redis 负责会话与限流。

旧版 `irc_sanctions`、`sanctions.bin` 和 SQLite 的 `sanctions.db` 不会自动迁移或删除。切换前应备份并核对有效处罚，在开放服务前通过控制台重新应用剩余时长。

## 集成测试

仅在隔离的测试库和 Redis 上运行。设置 `IRC_TEST_DBURL`、`IRC_TEST_DBUSER`、`IRC_TEST_DBPASS` 后执行 `.\gradlew.bat :irc-server:test --rerun-tasks` 可验证处罚持久化。再设置 `IRC_TEST_REDIS`、`IRC_TEST_CERT`、`IRC_TEST_KEY` 可运行两客户端 TLS 测试，用绝对路径为测试服务端指定与客户端内置证书匹配的证书和私钥。测试会写入临时账号、管理员权限设置、处罚记录和限流计数。

## 复验

1. 在独立库与空 Redis 上启动服务，两个客户端注册不同账号。检查大小写重复注册失败、错误密码失败、重启后仍可登录，数据库无明文密码。
2. 双向发送中文，核对发送者、回显、接收方和原版服务器聊天记录。10 秒内发送第 6 条应被拒绝。第二个连接登录同一账号，旧连接应收到 `S2CKickMessage` 并断开。
3. 控制台 `mute alice 5 test`，验证期间不能发言、到期恢复；再测永久禁言与 `unmute alice`。执行 `ban alice -1 test`，确认断线、重启后仍拒绝登录，`unban alice` 后可登录。
4. 仅在隔离环境停止 Redis，确认无法继续收发或登录。恢复服务后重新登录。退出世界并用 `stop` 停机，核对会话清理和 Hikari 关闭日志。
5. 从主菜单打开 `IRC`，注册、登录，进入世界后用 `.irc 你好` 验证收发；退回主菜单并重新打开 `IRC`，确认仍在线。普通账号执行 `.kick` 应被拒绝；管理员踢出目标后目标应能直接重登。登出后 `.irc 你好` 应提示登录，仍可接收另一账号的消息。
