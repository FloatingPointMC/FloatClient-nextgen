# ❌ 禁止上线

## 1. 上线结论

FloatClient-nextgen 0.0.3-SNAPSHOT 的 IRC 系统有 **11 项已确认阻断缺陷**，包括 2 项 P1 和 9 项 P2。本报告仅评估 IRC 服务端、共享协议、IRC 客户端及游戏内 IRC 命令和认证流程。通用游戏功能与加载器行为不计入上线判定。

隔离实验复现了解封后旧封禁仍然生效、1 秒禁言在 467 毫秒时已失效、封禁已提交却报告操作失败。IRC 客户端在心跳停发 50 秒后仍未进入重连。全新环境下 5 项测试通过，重复运行和既存数据分别触发了两处测试隔离缺陷。生产恢复、容量和 IRC 端到端验收仍缺少关键证据。

## 2. 项目概况

| 项目 | 审查基线 |
|---|---|
| 名称与版本 | FloatClient-nextgen / FloatClient IRC，0.0.3-SNAPSHOT，Git d5724b41a75ea90d2f418a185c1dc8cc279d05ab |
| 日期和环境 | 2026-12-23，本机 Windows、PowerShell、Zulu JDK 25.0.5.0.3，默认 PATH 是 Java 8、原 JAVA_HOME 是 17，仅在审查子进程选择 25 |
| 原始仓库盘点 | 255 个跟踪文件，192 个 Java 文件，6 个子工程。按会话提供的 AGENTS.md、README.md、IRC.md 核对，跟踪树未另列 AGENTS.md。原状态 MM .gitignore，暂存和未暂存改动均保留 |
| 构建 | Gradle Wrapper 9.6.0、Kotlin DSL、Architectury、Loom no-remap、Shadow，Minecraft Java 26.4。导出索引到临时目录并同步工作树 .gitignore，核对换行归一化后内容一致。既有 build 目录未作为本次构建依据 |
| 部署 | 单实例服务，独立 MariaDB、专用 Redis、TLS 证书与私钥、控制台。游戏由 Fabric 或 NeoForge 加载。未访问真实账号、生产 IRC、游戏服务器或线上数据库 |

### 模块与状态流

| 模块 | 职责与边界 |
|---|---|
| irc-common | FloatClient v8 的 6 类上行与 5 类下行消息、枚举与状态编解码、凭据及正文规则。非标准文本 IRC |
| irc-client | 虚拟线程发起连接，JDK TLS 1.2/1.3 与 HTTPS 主机名校验，回环使用资源内公钥证书。Netty 回调直接回心跳，其他事件交游戏线程 |
| irc-server | Main 解析系统属性优先的配置，先校验证书，再开账号库、Redis、处罚服务、处理器、监听和 JLine 控制台，最后宣布可用 |
| common | IRCGame 管理连接状态与消息展示，IRC 命令和登录界面负责输入、认证及管理操作 |
| fabric | Fabric 入口、元数据、公共代码变换、事件包、FPT 和 IRC 客户端打包 |
| neoforge | NeoForge 入口、TOML、平台依赖、变换及打包。两端均由游戏提供 Netty |

1. **建连与投递**　TCP/TLS → HTTP Upgrade /fpt → 二进制 WebSocket → FPT 握手匹配、消息方向和 ID → Peer 队列。IRCWebSocket.java 23–30、62–74 限制上行单帧及聚合长度 4096，核对 VarInt 前缀与实际长度。FPT NettyMessageDecoder 拒绝尾随字节。拆包与写完成由 Netty 处理。直播广播包含游客、刚登出者和发送者，异步写成功不代表对方展示成功。没有离线补偿、应用层消息确认或去重 ID。
2. **线程与负载**　IRCServer.java 41–49 每 50 ms 调度，ServerMessageHandler.java 57–78、90–122、294–343、361–410 每连接一个虚拟线程，最多 512 个业务 Peer，16 条待处理、64 个待完成写，8 个公平信号量许可。总数只覆盖已握手 Peer。每 20 tick 一个递增挑战，超过 15 次未确认在下一轮关闭。按账号散列到 1024 把锁，双账号按索引排序。聊天和已知管理员操作共用全局锁，广播 O(在线连接数)。
3. **账号与会话**　注册验证、Redis 固定窗口、PBKDF2-HMAC-SHA256 60 万轮及独立盐、MariaDB 用户名唯一约束，成功后另行登录。用户名按小写，邮箱仅格式校验，邀请码不兑换。账号池 1–8，取连接 3 秒。登录查处罚再写 60 秒租约，Redis 存摘要，余期不超过 30 秒时续期，空闲约 5 秒检查。后登录替换旧连接，旧连接条件删除路由并以 Lua 比对后撤销，防止删新会话。退出仅解绑，断线后游戏内等待约 600 tick 游客重连。
4. **权限与处罚**　控制台 op/deop 写外键表后刷新内存 ID 集合，管理命令获取双锁后重验权限和身份。处罚库另设 4 连接池和内存缓存。封禁落库后踢人并清租约，禁言仍接收消息。游戏名只展示。控制台可踢出、解禁和停机。
5. **停机与恢复**　Main.java 50–72 通过 latch 和 JVM hook 请求退出，逆序关闭控制台、ticker/监听、处理器及其任务、处罚服务、Redis、账号池。Peer.finally 尝试撤销后移除，失败依赖 TTL。重启重载管理员与处罚，旧 SQLite、文件及旧处罚表按 IRC.md 手工迁移。账号自助修改、注销、频道、私聊、群组和离线历史未定义，不以缺失判错。

## 3. 问题统计

| 等级 | 数量 | 是否阻断上线 |
|---|---:|---|
| P0 致命 | 0 | 是 |
| P1 严重 | 2 | 是 |
| P2 一般 | 9 | 是 |
| P3 轻微 | 0 | 是 |
| R 待验证风险 | 6 | R-001 至 R-005 需排除，R-006 取决于升级基线 |
| S 改进建议 | 3 | 否 |

## 4. 问题总览

| 编号 | 严重程度 | 所属模块 | 问题标题 | 验证状态 | 阻断上线 |
|---|---|---|---|---|---|
| P1-001 | P1 | irc-server 与 SanctionManager Core | 处罚替换中断后，成功解禁仍可恢复旧处罚 | 实际测试与静态复核 | 是 |
| P1-002 | P1 | irc-client、common | 客户端在握手完成后无法主动识别静默断链 | 实际测试与静态复核 | 是 |
| P2-001 | P2 | SanctionManager Core 的 MariaDB 适配器 | 限时处罚持久化丢失毫秒，可能提前解除 | 实际测试与静态复核 | 是 |
| P2-002 | P2 | SanctionManager API 与 Core | 数据库回读将撤销人误记成原处罚人并丢失撤销原因 | 静态逻辑确认 | 是 |
| P2-003 | P2 | SanctionManager API | 凭据回调结束后没有按约定清空临时字符数组 | 实际测试与静态复核 | 是 |
| P2-004 | P2 | irc-server | 封禁已写入数据库，Redis 清理失败时控制台只报告操作失败 | 实际测试与静态复核 | 是 |
| P2-005 | P2 | common、irc-common | 游戏输入框拒绝协议允许的聊天正文 | 实际测试与静态复核 | 是 |
| P2-006 | P2 | common | 误附认证参数的命令被拒绝后仍可在聊天历史中调出 | 静态逻辑确认 | 是 |
| P2-007 | P2 | irc-common | 全由不换行空格构成的正文和密码通过非空白检查 | 实际测试与静态复核 | 是 |
| P2-008 | P2 | irc-server 集成测试 | 两客户端测试重跑时共用注册限流窗口 | 实际测试与静态复核 | 是 |
| P2-009 | P2 | irc-server 集成测试 | 处罚持久化测试假定固定账号 7 从未被封禁 | 实际测试与静态复核 | 是 |
| R-001 | R | 数据库与依赖 | JDBC 公告及数据库链路可信性未闭环 | 待验证 | 是，证据不足 |
| R-002 | R | 并发与容量 | 处罚查询与广播串行化可能放大慢库影响 | 待验证 | 是，证据不足 |
| R-003 | R | 交付与兼容 | IRC 端到端验收及可重复构建证据不足 | 待验证 | 是，证据不足 |
| R-004 | R | 运维 | 生产恢复与敏感数据管理未验证 | 待验证 | 是，证据不足 |
| R-005 | R | 网络与生命周期 | 关键网络边界和关闭竞争缺少动态覆盖 | 待验证 | 是，证据不足 |
| R-006 | R | 数据库升级 | 旧账号表是否具备 email 列待核实 | 待验证 | 依升级范围 |
| S-001 | S | 日志与监控 | 补充业务与资源指标 | 工程建议 | 否 |
| S-002 | S | 构建 | 固定快照和生成依赖清单 | 工程建议 | 否 |
| S-003 | S | 测试 | 把测试跳过数纳入发布门禁 | 工程建议 | 否 |

## 5. 已确认问题详情

路径相对仓库根目录。共享库路径相对所列模块的源码根或独立项目，版本与来源见第 6 节。

### [P1-001] 处罚替换中断后，成功解禁仍可恢复旧处罚

**所属模块** irc-server 与 SanctionManager Core。

**问题位置** `irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sanctions.java` 的 apply 86–99、revoke 105–109、withdraw 111–114、status 71–79。同目录 `ServerMessageHandler.java` 的 moderateLocked 230–261。共享库 `sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/EntryServiceCore.java` 的 execute 406–432、withdraw 555–571、queryLatestActive 255–281，以及该 Core 包下 `storage/sql/database/MySQL.java` 的 insert 619–667、updateEntry 772–787。

**问题描述** 用新处罚替换旧处罚时，两次独立提交之间没有恢复机制。

**预期行为** 替换要么整体提交，要么继续使用原处罚。解除成功后同类旧处罚不应再次生效。

**实际行为** 旧永久封禁 A 和新处罚 B 可同时处于有效状态。服务重启后只找到最新的 B 并将其撤销，随后重新查到 A，用户依然无法登录。

**触发条件** 已有 A，B 插入提交成功，旧记录更新前进程退出或更新报错。恢复后在 B 过期前执行一次解封。

**问题证据** `service.execute(entry)` 内部已执行 JDBC commit，随后才调用 `withdraw(old,...)` 并另取连接。查询按执行时间和 ID 选最大记录。revoke 只撤销一条。进程内同步锁无法回滚已提交的数据。`irc-server/src/test/java/io/github/floatingpointmc/client/irc/server/SanctionsTest.java` 76–84 只测连续成功的替换和撤销。

**验证方式** 实际测试确认。在独立 audit2 库使用仅对第一条旧记录拒绝更新的临时触发器，A 永久，间隔 1.1 秒插入 B 60 秒，更新抛错。重新打开 Sanctions，执行 revoke 正常返回，banned 仍为 true，再次打开仍为 true。SQL 显示 A.status=0、B.status=1。此次模拟数据库更新失败，未强杀进程。

**根本原因** 数据库事务粒度小于业务操作粒度，且恢复时没有检查同账号同类型的多条有效记录。

**影响范围** 封禁和禁言的替换、撤销、到期及恢复。

**修改建议** 在共享库增加事务性替换操作，提交后刷新缓存。上线迁移检查历史冲突，按审计记录确认唯一有效项。解除操作验证撤销后的最终状态。

**回归测试建议** 在隔离库分别于插入后、旧记录更新前、提交后注入异常并重启，校验同类有效项最多一条，解除后为零，另一类处罚不受影响。

**上线阻断** 是。

### [P1-002] 客户端在握手完成后无法主动识别静默断链

**所属模块** irc-client、common。

**问题位置** `irc-client/src/main/java/io/github/floatingpointmc/client/irc/client/IRCClient.java` 的 connect 68–99、Handler.onConnectionInactive/onMessage/replyKeepAlive 179–208。`common/src/main/java/io/github/floatingpointmc/client/nextgen/irc/IRCGame.java` 的 tick 68–75、finish 347–353。FPT 0.1.1 源码 `io/github/floatingpointmc/fpt/transport/netty/NettySession.java` 第 28–39、65–77、86–99 行和 `NettyProvider.java` 第 87–115 行。

**问题描述** 已握手的客户端只回送收到的心跳，未给下一次收包设置期限。

**预期行为** 当对端心跳长期消失，客户端应结束旧连接并进入 IRC.md 第 36 行的游客重连流程。

**实际行为** 若链路静默且无 FIN、RST 或发送失败，客户端保留旧连接和界面状态，无法按时进入重连。

**触发条件** 登录或游客连接建立后网络中断，关闭通知也未到达，用户没有继续发包。

**问题证据** FPT 在握手完成时执行 `deadline.cancel(false)`，没有安装读空闲处理器。IRCClient 仅记录已回复编号。只要 `current != null`，tick 就返回。Windows、Zulu JDK 25，临时目录编译当前 IRCClient、CredentialRules 和 RequestRules，依赖来自工作区现有 Fabric 与服务端 JAR。回环临时端口、一次性匹配证书、一个 FPT WebSocket TLS 对端，握手后不发心跳。50 秒内无断线回调且 FPT 仍显示 1 个连接，显式 stop 后 5 秒内收到断线回调。

**验证方式** 静态逻辑和本机 TLS 静默对端实验。未模拟真实路由中断。

**根本原因** 服务端的应答超时无法保障客户端收到关闭事件。

**影响范围** 空闲客户端可能持续显示在线并漏收消息。

**修改建议** 连接建立后按单调时钟检查最近有效心跳时间，超时走一次断线回调，关闭时取消检查并隔离旧连接回调。

**回归测试建议** 停发心跳并保持 TCP 打开，验证超时、一次断线提示、约 600 个游戏 tick 后游客重连，并覆盖正常心跳及手动退出。

**上线阻断** 是

### [P2-001] 限时处罚持久化丢失毫秒，可能提前解除

**所属模块** SanctionManager Core 的 MariaDB 适配器。

**问题位置** `irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sanctions.java` 的 status 71–79、apply 94–98。`sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/EntryServiceCore.java` 的 execute 398–425、queryLatestActive 244–281。该 Core 包下 `storage/sql/database/MySQL.java` 的建表语句 69–82、validateDataTable 359–362、insert 643–644、resultSetToEntry 837–843。

**问题描述** 共享库按毫秒计算绝对截止时间，使用默认精度的 DATETIME 落库。

**预期行为** 从发出处罚到解除应覆盖指定秒数，重载记录不改变截止时刻。

**实际行为** 默认截断模式下，若在 12:00:00.900 开始禁言 1 秒，数据库回读截止值为 12:00:01.000，100 毫秒后即可判定过期。

**触发条件** 操作发生在非整秒时刻，且状态取自数据库。首次查询在 execute 使查询缓存失效后即可走此路径。

**问题证据** 查询未命中时，服务先按数据库时间过滤有效项。即使单条缓存保有毫秒值也无法修复已被过滤的结果。参见 [MariaDB DATETIME 默认精度](https://mariadb.com/docs/server/reference/data-types/date-and-time-data-types/datetime) 和 [降低时间精度时的截断规则](https://mariadb.com/docs/server/reference/sql-functions/date-time-functions/microseconds-in-mariadb)。

**验证方式** 实际测试及官方资料确认。MariaDB 12.3.3 实表为 DATETIME。在秒内约 740 毫秒施加 1 秒禁言，关闭并重开 Sanctions，距调用开始仅 467 毫秒 muted 已返回 false。

**根本原因** 内存与数据库时间精度不一致。

**影响范围** 所有限时禁言和封禁，尤其是最短 1 秒的处罚。

**修改建议** 将执行和截止时间统一迁移为 DATETIME(3) 或毫秒时间戳，同时更新建表和旧表校验。

**回归测试建议** 覆盖秒内 0、100、900 毫秒发起的短时处罚，核对首次查询、缓存命中、缓存淘汰及重启后截止时间。

**上线阻断** 是。

### [P2-002] 数据库回读将撤销人误记成原处罚人并丢失撤销原因

**所属模块** SanctionManager API 与 Core。

**问题位置** `irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sanctions.java` 的 apply 97–98、revoke 和 withdraw 105–114。`sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/EntryServiceCore.java` 的 withdraw 537–565，该 Core 包下 `service/storage/DatabaseStorageService.java` 的 updateRecord 186–205、`storage/sql/database/MySQL.java` 的 updateEntry 772–787 和 resultSetToEntry 853–867。`sanctionmanager-api/src/main/java/io/github/floatingpointmc/sanctionmanager/api/model/Entry.java` 的 getWithdrawnBy、getWithdrawalReason 130–151。

**问题描述** 撤销操作传入的操作者和原因只在内存中保留。

**预期行为** 重启后仍能查询实际撤销人和原因。

**实际行为** A 处罚，B 撤销。重新查询已撤销记录得到 A 与空原因。

**触发条件** 不同管理员或控制台撤销原处罚，随后回读数据库。

**问题证据** SQL 仅更新 status 位，读取时传入 `isWithdrawn ? executor : null` 和 `null`。API 对撤销人有明确约定。撤销标志本身仍然有效。

**验证方式** 静态逻辑确认。

**根本原因** SQL 模型未表示撤销元数据，适配器使用错误的替代值。

**影响范围** 解封、解除禁言及替换的管理审计。当前 IRC 界面不展示该字段。

**修改建议** 持久化撤销人、原因及时间，同一事务写入状态。历史缺失数据应明确标记为未知。

**回归测试建议** 由不同账号分别施加和撤销，重启并按 ID 查询，核对两名操作者、原因及撤销状态。

**上线阻断** 是。

### [P2-003] 凭据回调结束后没有按约定清空临时字符数组

**所属模块** SanctionManager API。

**问题位置** `sanctionmanager-api/src/main/java/io/github/floatingpointmc/sanctionmanager/api/credential/Credential.java` 的 usePassword 51–79、close 92–99。`sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/storage/sql/SanctionManagerDataSource.java` 的 getConnection 47–66。`irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sanctions.java` 的构造器 43–48。

**问题描述** API 文档明确保证回调结束时清零副本，实际只清空内部字段。

**预期行为** 无论回调是否抛异常，临时副本都被覆盖为零。

**实际行为** 正常和异常路径关闭凭据对象后，回调拿到的临时副本均未清零。

**触发条件** 处罚连接池创建物理连接时调用凭据提供器。

**问题证据** 第 74 行克隆数组，finally 只调用 close，后者只对 password 字段执行填零。隔离测试使用两字符合成数组，测试回调保留引用仅用于断言。正常和异常两次结果均为 `cleared=false`。

**验证方式** 实际测试确认。Windows、Zulu JDK 25，在临时目录用 `java -cp <本机 sanctionmanager-api-1.0-SNAPSHOT.jar> CredentialCheck.java` 运行，无网络或生产凭据。

**根本原因** 清理对象选错，临时变量与字段指向不同数组。

**影响范围** 数据库口令在进程堆内的可变副本残留。未发现该副本被对外输出，也未证明发生泄露。

**修改建议** 在 usePassword 的 finally 中填零 temporary，再按约定关闭对象。调用方同时清理自行创建的字符数组。

**回归测试建议** 对正常返回和异常回调分别断言数组全零，再验证重复 close 和新连接建立。

**上线阻断** 是。

### [P2-004] 封禁已写入数据库，Redis 清理失败时控制台只报告操作失败

**所属模块** irc-server。

**问题位置** `irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/` 下 `ConsoleThread.java` 的 run 70–76、handleCommand 97–102，`ServerMessageHandler.java` 的 moderateLocked 230–261、Peer.authenticate 503–508，`Sanctions.java` 的 apply 94–98，`Sessions.java` 的构造器 82–88、invalidate 119–121。

**问题描述** 封禁提交与清理租约共享同一错误提示，控制台无法判断账号实际状态。

**预期行为** 明确反馈封禁已生效，并指出会话清理失败。重试仅执行尚未完成的清理。

**实际行为** 控制台显示“管理操作失败”，但处罚已生效。若管理员重新执行原命令，会生成一条新处罚并重新计算期限。

**触发条件** 服务已启动，MariaDB 正常，Redis 已断开。控制台对已注册、当前离线且无既有处罚的账号执行一次合法封禁。

**问题证据** 控制台无 actor，无需校验操作者的 Redis 会话。第 254 行先提交处罚，第 257 行才调用同步 DEL。Redis 配置 REJECT_COMMANDS，断连时报错，异常直达控制台。恢复后登录仍会命中数据库封禁。此路径不依赖处罚替换故障。

**验证方式** 实际测试确认。对回环专用 Redis 39364 正常停机，向新构建 JAR 控制台提交临时离线账号 90 秒封禁。19:26:01 日志报告管理操作失败 RedisException，SQL 仍查到 1 条有效记录，随后独立读取命中封禁。

**根本原因** 将已提交的业务变更和后续清理视为一次不可区分的成功或失败。

**影响范围** 故障期间的处罚反馈、管理重试与处罚时长。

**修改建议** 记录已提交状态，单独报告清理失败。若安排重试，绑定旧会话版本，防止延迟删除后续合法登录的租约。

**回归测试建议** 在隔离测试中令 Redis 清理抛异常，校验提示、持久化记录数和截止时间，再解封重登并验证迟到清理不能影响新会话。

**上线阻断** 是。

### [P2-005] 游戏输入框拒绝协议允许的聊天正文

**所属模块** common、irc-common。

**问题位置** `common/src/main/java/io/github/floatingpointmc/client/nextgen/mixin/impl/EditBoxMixin.java` 第 20–21、39–61 行的 onInsert、onSetValue、floatClient$checkInput。相同 nextgen 目录下 `command/CommandRegistry.java` 的 onChat 67–83、`irc/IRCGame.java` 的 chat 102–110。`irc-common/src/main/java/io/github/floatingpointmc/client/irc/common/RequestRules.java` 的 validText 27–35。

**问题描述** 输入框把命令前缀也计入限额，且以 UTF-16 代码单元计算长度。

**预期行为** IRC.md 第 51 行和 `common/src/main/resources/assets/floatclient_nextgen/lang/en_US.lang` 第 391 行约定正文可输入 1–256 个有效字符，协议按码点计数。

**实际行为** 标准 `.irc ` 前缀下，ASCII 正文最多 251 个字符，纯补充平面字符最多 125 个。

**触发条件** 输入 252 个英文字母或 126 个 U+1F600 作为正文。

**问题证据** 两组均通过 validText，整条命令的 length 均为 257，超过 IRC_INPUT_LIMIT，回调取消输入。Minecraft 26.4 ChatScreen.init 字节码在偏移 67–70 将默认上限设为 256，Mixin 未扩展。

**验证方式** JDK 25 临时探针实测共享规则和长度，输入框取消路径静态确认，未运行游戏 GUI。

**根本原因** 传输字段和编辑控件使用不同计量单位及边界。

**影响范围** 双平台聊天，带原因的管理命令也消耗同一输入预算。

**修改建议** 仅对已识别 IRC 命令提供足够的编辑空间，按解析后的各字段校验，切回原版路径恢复原版限额。

**回归测试建议** 验证 251、252、256、257 个 BMP 及补充平面字符的键入、粘贴、选区替换和历史回填。

**上线阻断** 是

### [P2-006] 误附认证参数的命令被拒绝后仍可在聊天历史中调出

**所属模块** common。

**问题位置** `common/src/main/java/io/github/floatingpointmc/client/nextgen/mixin/impl/ChatScreenMixin.java` 的 onChat 42–56，同一 nextgen 目录下 `command/CommandRegistry.java` 的 onChat 67–83 及 `command/impl/irc/IRC.java` 的 execute 20–28。

**问题描述** 输入框把被拒绝的登录、注册命令连同附加参数保存到游戏会话历史。

**预期行为** 对已识别出含多余认证参数的指令，仅显示警告，不回填参数。

**实际行为** 事件已取消，Mixin 仍以原始 msg 调用 addRecentChat。

**触发条件** 用户误在登录或注册命令后加入参数并按回车，addToRecent 为 true。

**问题证据** `ci.cancel()` 没有从注入方法返回。对 Minecraft 26.4 字节码检查表明 ChatScreen.keyPressed 提交时传 true，ChatComponent.addRecentChat 偏移 34–39 将新字符串添加到 recentChat，ChatScreen.moveInHistory 读取历史并调用 setValue。此处仅确认本地会话可回调，未发现点命令因此写入斜杠命令文件或发送给原版服务器。

**验证方式** 静态逻辑确认及原版字节码复核。

**根本原因** 事件取消和历史保存缺少独立判断。

**影响范围** 误输入参数的玩家，旁观或共用当前游戏会话时可能看到原始参数。

**修改建议** 为命令处理结果增加历史策略，登录和注册的多余参数不进入历史，拒绝输入分支也应用相同策略。

**回归测试建议** 仅用无敏感含义的测试占位符触发错误，确认上下键无法恢复参数，正常聊天仍可回调。

**上线阻断** 是

### [P2-007] 全由不换行空格构成的正文和密码通过非空白检查

**所属模块** irc-common。

**问题位置** `irc-common/src/main/java/io/github/floatingpointmc/client/irc/common/CredentialRules.java` 的 validPassword 第 20–26、34–43 行，同目录 `RequestRules.java` 的 validText 27–35。`irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/ServerMessageHandler.java` 的 preprocess 125–144。

**问题描述** 全空白判定没有包含不换行空格。

**预期行为** 按 IRC.md 第 36、51 行拒绝完全由空白构成的输入。

**实际行为** U+00A0 重复八次时，validText 和 validPassword 均返回 true。

**触发条件** 正文或新密码只包含这类空格，其他约束满足。

**问题证据** 相同长度的 U+0020 和 U+3000 均返回 false。U+00A0 的 Character.isSpaceChar 返回 true，Character.isWhitespace 返回 false，SPACE_SEPARATOR 也未被文本过滤器拒绝。

**验证方式** JDK 25 临时探针直接调用当前源码编译的两个共享规则类，未使用真实账号。

**根本原因** String.isBlank 和 Character.isWhitespace 对空白的定义比约定范围窄。

**影响范围** 两端输入校验和依赖 validText 的原因字段，可接受视觉空白内容。

**修改建议** 对新输入统一使用同时覆盖 isWhitespace 和 isSpaceChar 的全空白判定，不对密码进行 strip。为现有账号保留兼容登录与迁移路径。

**回归测试建议** 检查普通空格、U+00A0、U+2007、U+202F 及混合可见字符，验证旧账号可按策略迁移。

**上线阻断** 是

### [P2-008] 两客户端测试重跑时共用注册限流窗口

**所属模块** irc-server 集成测试

**问题位置** irc-server/src/test/java/io/github/floatingpointmc/client/irc/server/GuestChatTest.java，operatorChangesAffectLiveChatAndPermissions 第 55–60 行、guestReceivesLiveChatBeforeLoginAndAfterLogout 第 93–107 行、Player.registerAndLogin 第 133–137 行。主源码包 ServerMessageHandler.java 的 Peer.authenticate 第 460–477 行，Sessions.java 的 ALLOW 第 62–72 行及 allow 第 123–130 行。

**问题描述** 两个用例随机化用户名，但复用同一 Redis、同一回环 IP 的注册计数。

**预期行为** 在同一隔离测试环境重复运行测试应得到相同结果。

**实际行为** 第二轮仅第一次注册有额度，后续注册得到踢出包，两个用例都在前置阶段失败。

**触发条件** 首轮四次注册后在 600 秒窗口内重跑，且该 Redis 逻辑库没有重置。

**问题证据** 19:21:00 首轮聊天套件通过，19:25:29 重跑分别在第 60、95 行断言失败。XML 显示第 135 行期待 S2CAcceptedMessage 却收到 S2CKickMessage。切换到空 Redis 库后两项均通过。服务端以 register:ip 为桶执行 5 次上限，计数跨 JVM。测试 XML 未记录踢出枚举。

**验证方式** 实际测试确认，并复核 Lua 计数和错误分支。

**根本原因** 随机账号未隔离 IP 级共享状态。

**影响范围** 本地与 CI 重跑的可信度。生产限流符合约定。

**修改建议** 每轮创建独占临时 Redis 实例或逻辑库，测试结束回收。保持生产限流不变。

**回归测试建议** 同一主机连续执行两轮全套，并另测第六次注册被限流。

**上线阻断** 是

### [P2-009] 处罚持久化测试假定固定账号 7 从未被封禁

**所属模块** irc-server 集成测试

**问题位置** irc-server/src/test/java/io/github/floatingpointmc/client/irc/server/SanctionsTest.java 第 31、39–46 行 persistsAndWithdrawsIndependentSanctions，主源码包 Sanctions.java 第 59–60、71–79 行 banned 和 status。

**问题描述** 用例对未自行创建的操作者 ID 作无封禁断言。

**预期行为** 验证施罚没有误伤操作者时，应控制或记录操作者的初始状态。

**实际行为** 其他实验已封禁 7 时断言报错，即使本次处罚没有波及操作者。

**触发条件** 隔离 MariaDB 存在账号 7 的有效封禁，Redis 是否空白无关。

**问题证据** 同库的故障实验于 19:26:01 封禁临时账号 7 至 19:27:31，SQL 核对目标 UUID 的低位为 7。19:26:52 测试第 46 行 expected false, was true。此时返回 true 符合业务语义。

**验证方式** 实际测试确认。该轮共享了审查实验库，不能据此判断服务端错误封禁。

**根本原因** 只有处罚目标使用随机 ID，操作者固定且无前置状态保障。

**影响范围** 复用隔离数据库的处罚回归测试。

**修改建议** 在独占测试库中分配两名独立测试账号，断言操作前后的状态差异。

**回归测试建议** 先准备一条与本次测试无关的账号 7 处罚，再运行用例并核对原记录未变。

**上线阻断** 是

## 6. 第三方依赖审查结果

以下全仓依赖清单保留原始扫描范围，仅与 IRC 相关的发现计入判定。按六个模块的声明与 Gradle 实际解析结果、Maven 本地源包、成品条目和测试运行交叉核对。首次从根项目跨项目读取图谱被 Gradle 锁检查拒绝，改成各项目自己的只读解析任务后七个任务全部成功，所查配置无 FAILED 或 ERROR。版本包含平台约束、插件标记及 Loom 生成的组件，不能把组件条数当成 JAR 数。

| 依赖名称 | 实际版本 | 用途 | 审查结果 | 已知问题 | 建议 |
|---|---|---|---|---|---|
| Gradle Wrapper | 9.6.0 | 构建 | [官方 Wrapper 摘要](https://services.gradle.org/distributions/gradle-9.6.0-wrapper.jar.sha256)与本地 SHA-256 相符 | 分发包未固定校验和，检查任务提示 Gradle 10 弃用项 | 保留校验记录 |
| Architectury Plugin / Loom / Shadow | 3.5.170 / 1.17.495 / 9.6.1 | 多平台变换与合包 | 前两者由 SNAPSHOT 解析，插件构建成功 | 本次 IRC 合包成功 | 核对正式产物 |
| Minecraft / Fabric / NeoForge | 26.4 / Loader 0.20.1、API 0.169.3+26.4 / 26.4.0.21-beta，Architectury API 22.0.3 | IRC 客户端宿主 | 两端由游戏提供 Netty | 未完成 IRC 界面联调 | 核验 IRC 连接和命令 |
| FPT | 0.1.1 | 协议、握手、传输 | 本地源码核对 NettyProvider、NettySession、编解码、EventGroup 和 WebSocketTransport，单连接创建事件组，握手期限 10 秒后不负责保活 | P1-002 是接入层读超时缺失 | 接入层跟踪心跳 |
| SanctionManager core / api | 1.0-SNAPSHOT | 处罚、MariaDB、内存缓存 | 独占 mavenLocal，核对本地源包与独立源码、二进制。未使用 MySQL 驱动、PostgreSQL、SQLite 分支 | P1-001、P2-001 至 003 | 修复共享库和适配层，联动旧表升级 |
| StandaloneEvent common / api | 游戏 1.7 / 1.6，服务端 1.6 / 1.5 | 事件注册与派发 | 不同 JVM 分开使用，客户端单独合并同包模块。核对注册、注销、反射调用与异常传播 | 监听器异常会向调用方传播，不能假定自动隔离 | 验证停用和重入 |
| [Netty](https://github.com/netty/netty/security/advisories) | 4.2.19.Final | NIO、TLS、HTTP、WebSocket、DNS | 服务端 BOM 与游戏解析版本相符，客户端包不重复捆绑。sendAsync 观察写结果，retain 与下游释放按编解码器边界配对 | 本次 OSV 未命中，未对全部 native 路径作长期验证 | 保留整包兼容测试 |
| [Lettuce](https://redis.io/docs/latest/develop/clients/lettuce/) / Reactor | 7.9.0.RELEASE / 3.8.7 | 阻塞式 Redis 门面、异步底层 | 共享连接、3 秒超时、请求队列 1024、断线拒绝，关闭连接后关闭客户端 | P2-004 是业务层部分提交 | 隔离清理错误 |
| [HikariCP](https://github.com/brettwooldridge/HikariCP) | 7.1.0 | 两个独立 SQL 池 | 账号连接与语句按作用域释放，关闭日志可见 | 池等待上限不代表查询上限 | 见 R-002 |
| [MariaDB Connector/J](https://github.com/mariadb-corporation/mariadb-connector-j/security/advisories) | 3.5.10 | 运行期 JDBC | 服务发现存在，实际连接 MariaDB 12.3.3 | 4 条命中，详见下文 | 验证 [3.5.11](https://github.com/mariadb-corporation/mariadb-connector-j/releases/tag/3.5.11) 或含同等修复版本 |
| [Log4j](https://logging.apache.org/security.html) / SLF4J | API、Core、桥 2.26.0，SLF4J 编译 2.0.17、运行 2.0.20 | 控制台及归档 | Shadow 合并服务和插件缓存，JLine、滚动文件在实测中工作 | API JSON 公告未见触发路径，详见下文 | 2.26.1 已修复该项 |
| JLine | 服务端 4.4.3，NeoForge 解析 reader 3.20.0 | 控制台与游戏平台库 | 两者分离，服务端 stop 正常 | 旧 reader 的 HISTORY_IGNORE 公告，未发现项目配置该选项 | 由加载器侧复核 3.30.15 或后续修复 |
| Gson | 服务端 2.10.1，其他见清单 | 数据处理 | 已核对服务端解析版本 | 本次 OSV 未命中 | 随依赖升级复核 |
| Lombok、JetBrains Annotations、JUnit | 1.18.46、26.1.0、6.0.0 | 编译期生成、标注、测试 | 处理器与平台任务运行通过 | 测试隔离问题见 P2-008、P2-009 | 测试固定夹具 |
| 外部数据库、缓存 | 本次 MariaDB 12.3.3、Windows Redis 3.0.504 | 集成验证 | Lua、租约、限流和持久化均实际调用 | 本机旧 Redis 只作功能夹具，生产版本与支持期未知 | 用生产同版重验 |

### 公告适用性与来源

使用 [OSV 批量接口](https://google.github.io/osv.dev/post-v1-querybatch/) 查询 256 个公开坐标，8 个坐标共 18 条命中。仅传公开包名和版本。18 个本地、内部或时间戳快照坐标未纳入批量查询。OSV 为空不能证明无缺陷，未能逐项取得所有组件的维护承诺或未来支持周期。在线材料只用于防御性版本和配置核对。

- MariaDB 3.5.10 命中 [XA 恢复](https://github.com/mariadb-corporation/mariadb-connector-j/security/advisories/GHSA-4jq2-8v3c-97w8)、[本地文件导入](https://github.com/mariadb-corporation/mariadb-connector-j/security/advisories/GHSA-fhx5-2xqw-2cgm)、[结果字符集](https://github.com/mariadb-corporation/mariadb-connector-j/security/advisories/GHSA-grfq-r75j-rw9x)、[响应长度处理](https://github.com/mariadb-corporation/mariadb-connector-j/security/advisories/GHSA-h599-m3w5-9m7x)。未发现 XA 恢复调用或业务批量导入。后两项涉及普通连接，异常服务端、链路或字符集变化条件尚未排除，见 R-001。四项在 3.5 分支的修复点均为 3.5.11。
- [Log4j API 公告](https://github.com/advisories/GHSA-qv9r-c865-cp47)涉及 MapMessage 中非有限浮点数的 JSON 序列化。本项目为 PatternLayout 文本日志，未见该组合。NeoForge 的 [JLine 公告](https://github.com/advisories/GHSA-5q95-hrpc-m3w3)依赖历史过滤配置，不等同于服务端 JLine 4.4.3 受影响。
- 其余 12 条只出现在根构建 classpath。Guava 31.0.1-jre 涉及临时文件和反序列化，BeanUtils 1.9.4 涉及属性访问，Compress 1.18 涉及异常归档，Lang 3.12.0 涉及递归，Text 1.9 涉及插值。未确认本工程向这些 API 传入能触发问题的数据。构建环境仍应限制输入来源，更新上游插件后复核。对应修复分支可查下方逐项公告。没有因单纯版本落后计入产品 Bug。

- com.google.guava:guava:31.0.1-jre　[GHSA-5mg8-w23w-74h3](https://github.com/advisories/GHSA-5mg8-w23w-74h3)、[GHSA-7g45-4rm6-3mm3](https://github.com/advisories/GHSA-7g45-4rm6-3mm3)、[GHSA-xxph-c9ww-hj94](https://github.com/advisories/GHSA-xxph-c9ww-hj94)
- commons-beanutils:commons-beanutils:1.9.4　[GHSA-wxr5-93ph-8wr9](https://github.com/advisories/GHSA-wxr5-93ph-8wr9)
- org.apache.commons:commons-compress:1.18　[GHSA-4g9r-vxhx-9pgx](https://github.com/advisories/GHSA-4g9r-vxhx-9pgx)、[GHSA-53x6-4x5p-rrvv](https://github.com/advisories/GHSA-53x6-4x5p-rrvv)、[GHSA-7hfm-57qf-j43q](https://github.com/advisories/GHSA-7hfm-57qf-j43q)、[GHSA-crv7-7245-f45f](https://github.com/advisories/GHSA-crv7-7245-f45f)、[GHSA-mc84-pj99-q6hh](https://github.com/advisories/GHSA-mc84-pj99-q6hh)、[GHSA-xqfj-vm6h-2x34](https://github.com/advisories/GHSA-xqfj-vm6h-2x34)
- org.apache.commons:commons-lang3:3.12.0　[GHSA-j288-q9x7-2f5v](https://github.com/advisories/GHSA-j288-q9x7-2f5v)
- org.apache.commons:commons-text:1.9　[GHSA-599f-7c49-w659](https://github.com/advisories/GHSA-599f-7c49-w659)
- org.apache.logging.log4j:log4j-api:2.26.0　[GHSA-qv9r-c865-cp47](https://github.com/advisories/GHSA-qv9r-c865-cp47)
- org.jline:jline-reader:3.20.0　[GHSA-5q95-hrpc-m3w3](https://github.com/advisories/GHSA-5q95-hrpc-m3w3)
- org.mariadb.jdbc:mariadb-java-client:3.5.10　[GHSA-4jq2-8v3c-97w8](https://github.com/advisories/GHSA-4jq2-8v3c-97w8)、[GHSA-fhx5-2xqw-2cgm](https://github.com/advisories/GHSA-fhx5-2xqw-2cgm)、[GHSA-grfq-r75j-rw9x](https://github.com/advisories/GHSA-grfq-r75j-rw9x)、[GHSA-h599-m3w5-9m7x](https://github.com/advisories/GHSA-h599-m3w5-9m7x)

<details>
<summary>展开 Gradle 实际组件清单（274 条，含传递依赖）</summary>

F 和 N 分别表示 Fabric 和 NeoForge。编、运、测分别表示编译、运行和测试运行配置。项目间依赖见第 2 节，Gradle 内部根对象未计入。组件出现在图中不代表被打入成品。

| 坐标与解析版本 | 工程及配置 |
|---|---|
| architectury-plugin:architectury-plugin.gradle.plugin:3.5-SNAPSHOT:20260914.141636-1 | 根（插件） |
| at.yawk.lz4:lz4-java:1.12.1-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| biz.aQute.bnd:biz.aQute.bnd.annotation:7.1.0 | 服务端（编） |
| blue.endless:jankson:1.2.3 | 根（插件） |
| com.azure:azure-json:1.4.0 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.electronwill.night-config:core:3.6.6 | 根（插件） |
| com.electronwill.night-config:core:3.9.0 | N（测、编、运） |
| com.electronwill.night-config:toml:3.6.6 | 根（插件） |
| com.electronwill.night-config:toml:3.9.0 | N（测、编、运） |
| com.fasterxml.woodstox:woodstox-core:7.1.1 | 根（插件） |
| com.github.oshi:oshi-common:7.7.2 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.github.oshi:oshi-core-ffm:7.7.2 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.google.code.findbugs:jsr305:3.0.2 | N（编），根（插件） |
| com.google.code.gson:gson:2.10.1 | 服务端（测、编、运） |
| com.google.code.gson:gson:2.14.0 | 根（插件） |
| com.google.code.gson:gson:2.15.0 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.google.errorprone:error_prone_annotations:2.38.0 | 服务端（编） |
| com.google.errorprone:error_prone_annotations:2.48.0 | 根（插件） |
| com.google.errorprone:error_prone_annotations:2.52.0 | N（测、编、运） |
| com.google.guava:failureaccess:1.0.1 | 根（插件） |
| com.google.guava:failureaccess:1.0.3 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.google.guava:guava:31.0.1-jre | 根（插件） |
| com.google.guava:guava:33.8.0-jre | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava | N（测、编、运），根（插件） |
| com.google.j2objc:j2objc-annotations:1.3 | 根（插件） |
| com.google.j2objc:j2objc-annotations:3.1 | N（测、编、运） |
| com.gradleup.shadow:com.gradleup.shadow.gradle.plugin:9.6.1 | 根（插件） |
| com.gradleup.shadow:shadow-gradle-plugin:9.6.1 | 根（插件） |
| com.ibm.icu:icu4j:78.3 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.microsoft.azure:msal4j:1.24.1 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:authlib:13.0.85 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:blocklist:1.0.10 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:brigadier:1.3.11 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:datafixerupper:11.0.22 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:datafixerupper:6.0.8 | 根（插件） |
| com.mojang:jtracy:1.14.42 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:logging:1.7.12 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:patchy:2.2.10 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.mojang:text2speech:1.19.12 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| com.opencsv:opencsv:5.4 | 根（插件） |
| com.seedfinding:mc_biome:1.171.1 | F（编） |
| com.seedfinding:mc_core:1.210.0 | F（编） |
| com.seedfinding:mc_math:1.171.0 | F（编） |
| com.seedfinding:mc_noise:1.171.1 | F（编） |
| com.seedfinding:mc_seed:1.171.2 | F（编） |
| com.viaversion:viaaprilfools-common:4.3.0 | F（编） |
| com.viaversion:viabackwards-common:5.13.0 | F（编） |
| com.viaversion:viafabricplus-api:5.2.0 | F（编） |
| com.viaversion:viaversion-common:5.13.1-SNAPSHOT:20261212.100612-5 | F（编） |
| com.viaversion:viaversion-common:5.13.1-SNAPSHOT:20261215.201510-13 | 共享（编） |
| com.zaxxer:HikariCP:7.1.0 | 服务端（测、编、运） |
| commons-beanutils:commons-beanutils:1.9.4 | 根（插件） |
| commons-codec:commons-codec:1.22.0 | 根（插件） |
| commons-codec:commons-codec:1.23.0 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| commons-collections:commons-collections:3.2.2 | 根（插件） |
| commons-io:commons-io:2.22.0 | F（测、编、运），N（测、编、运），共享（测、编、运），根（插件） |
| commons-logging:commons-logging:1.2 | 根（插件） |
| de.oceanlabs.mcp:mcinjector:3.8.0 | 根（插件） |
| dev.architectury.loom-no-remap:dev.architectury.loom-no-remap.gradle.plugin:1.17-SNAPSHOT:20261202.131845-1 | 根（插件） |
| dev.architectury:architectury-injectables:1.0.10 | 共享（编） |
| dev.architectury:architectury-loom:1.17.495 | 根（插件） |
| dev.architectury:architectury-neoforge:22.0.3 | N（测、编、运） |
| dev.architectury:architectury-transformer:5.2.92 | 根（插件） |
| dev.architectury:at:1.0.1 | 根（插件） |
| dev.architectury:mercury:0.4.3.18 | 根（插件） |
| dev.architectury:refmap-remapper:1.0.5 | 根（插件） |
| dev.architectury:tiny-remapper:1.1.0 | 根（插件） |
| gradle.plugin.org.jetbrains.gradle.plugin.idea-ext:gradle-idea-ext:0.10 | 根（插件） |
| io.github.floatingpointmc:fpt-client:0.1.1 | F（打包、测、运），N（打包、测、运），客户端（测、编、运），服务端（测） |
| io.github.floatingpointmc:fpt-common:0.1.1 | F（打包、测、编、运），N（打包、测、编、运），共享（编），协议（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.github.floatingpointmc:fpt-protocol:0.1.1 | F（打包、测、编、运），N（打包、测、编、运），共享（编），协议（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.github.floatingpointmc:fpt-server:0.1.1 | 服务端（测、编、运） |
| io.github.floatingpointmc:fpt-transport-api:0.1.1 | F（打包、测、运），N（打包、测、运），客户端（测、编、运），服务端（测、编、运） |
| io.github.floatingpointmc:fpt-transport-netty-websocket:0.1.1 | F（打包、测、运），N（打包、测、运），客户端（测、编、运），服务端（测） |
| io.github.floatingpointmc:fpt-transport-netty:0.1.1 | F（打包、测、运），N（打包、测、运），客户端（测、编、运），服务端（测、编、运） |
| io.github.floatingpointmc:sanctionmanager-api:1.0-SNAPSHOT | 服务端（测、编、运） |
| io.github.floatingpointmc:sanctionmanager-core:1.0-SNAPSHOT | 服务端（测、编、运） |
| io.github.llamalad7:mixinextras-fabric:0.5.5 | F（测、编、运），共享（测、编、运） |
| io.github.llamalad7:mixinextras-neoforge:0.5.5 | N（测、编、运） |
| io.github.vlouboos:standaloneevent-api:1.5 | 服务端（测、编、运） |
| io.github.vlouboos:standaloneevent-api:1.6 | 共享（事件、编） |
| io.github.vlouboos:standaloneevent-common:1.6 | 服务端（测、编、运） |
| io.github.vlouboos:standaloneevent-common:1.7 | 共享（事件、编） |
| io.lettuce:lettuce-core:7.9.0.RELEASE | 服务端（测、编、运） |
| io.netty:netty-bom:4.2.19.Final | 服务端（测、编、运） |
| io.netty:netty-buffer:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.netty:netty-codec-base:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.netty:netty-codec-compression:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、运），服务端（测、编、运） |
| io.netty:netty-codec-dns:4.2.19.Final | 服务端（测、编、运） |
| io.netty:netty-codec-http:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、运），服务端（测、编、运） |
| io.netty:netty-common:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.netty:netty-handler:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.netty:netty-resolver-dns:4.2.19.Final | 服务端（测、编、运） |
| io.netty:netty-resolver:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.netty:netty-transport-classes-epoll:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运） |
| io.netty:netty-transport-classes-kqueue:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运） |
| io.netty:netty-transport-native-epoll:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运） |
| io.netty:netty-transport-native-kqueue:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运） |
| io.netty:netty-transport-native-unix-common:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.netty:netty-transport:4.2.19.Final | F（测、编、运），N（测、编、运），共享（测、编、运），客户端（测、编、运），服务端（测、编、运） |
| io.projectreactor:reactor-core:3.8.7 | 服务端（测、编、运） |
| it.unimi.dsi:fastutil:8.5.19 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| it.unimi.dsi:fastutil:8.5.6 | 根（插件） |
| net.fabricmc.fabric-api:fabric-advancement-api-v1:1.0.11+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-api-base:2.1.2+59cb0b3b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-api-deprecated:0.169.3+26.4 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-api-lookup-api-v1:2.0.31+24b2efa972 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-api:0.169.3+26.4 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-biome-api-v1:20.2.8+2519ef3672 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-block-api-v1:3.2.0+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-block-getter-api-v2:2.0.15+42ae23a172 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-client-gametest-api-v1:6.0.25+fae1020b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-command-api-v2:4.0.4+0d7d78ed72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-content-registries-v0:16.0.1+10acde1b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-convention-tags-v2:4.12.4+f30078ad72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-crash-report-info-v1:1.0.11+24b2efa972 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-creative-tab-api-v1:5.0.32+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-data-attachment-api-v1:2.2.52+69b0445972 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-data-generation-api-v1:28.0.14+a287670172 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-debug-api-v1:1.0.12+dc58e40672 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-dimensions-v1:5.1.29+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-entity-events-v1:6.0.11+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-events-interaction-v0:5.3.22+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-game-rule-api-v1:5.0.4+a287670172 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-gametest-api-v1:4.0.53+24b2efa972 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-item-api-v1:15.0.6+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-key-mapping-api-v1:2.1.4+4382210272 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-lifecycle-events-v1:4.1.15+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-loot-api-v3:4.0.19+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-menu-api-v1:2.0.47+a287670172 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-message-api-v1:7.1.4+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-mod-protocol-api-v1:1.0.5+7459749272 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-model-loading-api-v1:8.1.3+676b821d72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-networking-api-v1:6.4.9+baf6b6fc72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-object-builder-api-v1:25.0.17+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-particles-v1:5.0.41+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-permission-api-v1:2.0.6+25a25de172 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-recipe-api-v1:10.0.24+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-registry-sync-v0:8.1.13+e21f894972 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-renderer-api-v1:18.0.2+8eb8180072 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-renderer-indigo:10.0.2+7677376772 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-rendering-fluids-v1:7.0.2+9745379772 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-rendering-v1:30.0.3+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-resource-conditions-api-v1:7.0.3+a287670172 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-resource-loader-v0:3.3.36+4fc5413f72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-resource-loader-v1:3.1.8+3a27814372 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-screen-api-v1:6.0.8+766e951b72 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-serialization-api-v1:2.0.13+c31dc04672 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-sound-api-v1:2.0.11+24b2efa972 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-tag-api-v1:2.1.20+24b2efa972 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-transfer-api-v1:8.0.40+e9f5732772 | F（测、编、运） |
| net.fabricmc.fabric-api:fabric-transitive-access-wideners-v1:9.0.8+fae1020b72 | F（测、编、运） |
| net.fabricmc.unpick:unpick-format-utils:3.0.0-beta.13 | 根（插件） |
| net.fabricmc.unpick:unpick:3.0.0-beta.13 | 根（插件） |
| net.fabricmc:class-tweaker:0.3.0-beta.2 | 根（插件） |
| net.fabricmc:dev-launch-injector:0.2.1+build.8 | F（测、运），N（测、运），共享（测、运） |
| net.fabricmc:fabric-loader:0.20.1 | F（测、编、运），共享（编） |
| net.fabricmc:fabric-log4j-util:1.0.2 | F（测、运），共享（测、运） |
| net.fabricmc:fabric-loom-native:0.2.0 | 根（插件） |
| net.fabricmc:lorenz-tiny:4.0.2 | 根（插件） |
| net.fabricmc:mapping-io:0.8.0 | 根（插件） |
| net.fabricmc:mercury:0.4.2 | 根（插件） |
| net.fabricmc:mercurymixin:0.2.2 | 根（插件） |
| net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| net.fabricmc:stitch:0.6.2 | 根（插件） |
| net.fabricmc:tiny-mappings-parser:0.3.0+build.17 | 根（插件） |
| net.fabricmc:tiny-remapper:0.14.0 | 根（插件） |
| net.java.dev.jna:jna-platform:5.19.1-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| net.java.dev.jna:jna:5.19.1-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| net.jodah:typetools:0.6.3 | N（测、编、运） |
| net.minecraft:minecraft-merged-2204ce58e8:26.4 | F（测、编、运） |
| net.minecraft:minecraft-merged-84cd275351:26.4 | 共享（测、编、运） |
| net.minecraft:neoforge-26.4.0.21-beta-minecraft-merged-84cd275351:26.4 | N（测、编、运） |
| net.minecraftforge:DiffPatch:2.0.7 | 根（插件） |
| net.minecrell:terminalconsoleappender:1.3.0 | N（测、编、运） |
| net.neoforged.accesstransformers:at-parser:11.0.2 | N（测、编、运） |
| net.neoforged.fancymodloader:earlydisplay:13.0.0 | N（测、编、运） |
| net.neoforged.fancymodloader:loader:13.0.0 | N（测、编、运） |
| net.neoforged:JarJarMetadata:0.5.3 | N（测、编、运） |
| net.neoforged:JarJarSelector:0.5.3 | N（测、编、运） |
| net.neoforged:accesstransformers:11.0.2 | N（测、编、运） |
| net.neoforged:bus:8.0.5 | N（测、编、运） |
| net.neoforged:mergetool:2.0.7 | N（测、编、运） |
| net.neoforged:neoforge:26.4.0.21-beta | N（平台） |
| net.neoforged:srgutils:1.0.10 | N（测、编、运） |
| net.raphimc:ViaLegacy:3.1.1-SNAPSHOT:20261211.201918-19 | F（编） |
| net.sf.jopt-simple:jopt-simple:5.0.4 | F（测、编、运），N（测、编、运），共享（测、编、运），根（插件） |
| org.apache.ant:ant-launcher:1.10.17 | 根（插件） |
| org.apache.ant:ant:1.10.17 | 根（插件） |
| org.apache.commons:commons-collections4:4.4 | 根（插件） |
| org.apache.commons:commons-compress:1.18 | 根（插件） |
| org.apache.commons:commons-compress:1.28.0 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.apache.commons:commons-lang3:3.12.0 | 根（插件） |
| org.apache.commons:commons-lang3:3.22.0 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.apache.commons:commons-text:1.9 | 根（插件） |
| org.apache.logging.log4j:log4j-api:2.26.0 | F（测、编、运），N（测、编、运），共享（测、编、运），服务端（处理器、测、编、运） |
| org.apache.logging.log4j:log4j-api:2.26.1 | 根（插件） |
| org.apache.logging.log4j:log4j-core:2.26.0 | F（测、编、运），N（测、编、运），共享（测、编、运），服务端（处理器、测、编、运） |
| org.apache.logging.log4j:log4j-core:2.26.1 | 根（插件） |
| org.apache.logging.log4j:log4j-slf4j2-impl:2.26.0 | F（测、编、运），N（测、编、运），共享（测、编、运），服务端（测、运） |
| org.apache.maven:maven-api-annotations:4.0.0-rc-5 | 根（插件） |
| org.apache.maven:maven-api-xml:4.0.0-rc-5 | 根（插件） |
| org.apache.maven:maven-artifact:3.10.0 | N（测、编、运） |
| org.apache.maven:maven-xml:4.0.0-rc-5 | 根（插件） |
| org.cadixdev:at:0.1.0-rc1 | 根（插件） |
| org.cadixdev:bombe:0.3.4 | 根（插件） |
| org.cadixdev:lorenz:0.5.7 | 根（插件） |
| org.checkerframework:checker-qual:3.12.0 | 根（插件） |
| org.codehaus.plexus:plexus-utils:3.6.2 | N（测、编、运） |
| org.codehaus.plexus:plexus-utils:4.0.3 | 根（插件） |
| org.codehaus.plexus:plexus-xml:4.1.1 | 根（插件） |
| org.codehaus.woodstox:stax2-api:4.2.2 | 根（插件） |
| org.jcraft:jorbis:0.0.17 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.jdom:jdom2:2.0.6.1 | 根（插件） |
| org.jetbrains.kotlin:kotlin-metadata-jvm:2.4.10 | 根（插件） |
| org.jetbrains.kotlin:kotlin-reflect:2.3.21 | 根（插件） |
| org.jetbrains.kotlin:kotlin-stdlib-jdk7:1.8.0 | 根（插件） |
| org.jetbrains.kotlin:kotlin-stdlib-jdk8:1.8.0 | 根（插件） |
| org.jetbrains.kotlin:kotlin-stdlib:2.3.21 | 根（插件） |
| org.jetbrains:annotations:13.0 | 根（插件） |
| org.jetbrains:annotations:26.1.0 | F（处理器、编），N（处理器、编），共享（处理器、编），协议（处理器、编），客户端（处理器、编），服务端（处理器、编） |
| org.jline:jline-reader:3.20.0 | N（测、编、运） |
| org.jline:jline-terminal:3.20.0 | N（测、编、运） |
| org.jline:jline:4.4.3 | 服务端（测、编、运） |
| org.joml:joml:1.10.9 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.jspecify:jspecify:1.0.0 | 服务端（测、编、运） |
| org.jspecify:jspecify:1.0.1 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.junit.jupiter:junit-jupiter-api:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.junit.jupiter:junit-jupiter-engine:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.junit.jupiter:junit-jupiter-params:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.junit.jupiter:junit-jupiter:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.junit.platform:junit-platform-commons:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.junit.platform:junit-platform-engine:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.junit.platform:junit-platform-launcher:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.junit:junit-bom:6.0.0 | 协议（测），客户端（测），服务端（测） |
| org.lwjgl:lwjgl-freetype:3.4.3-mojang-2.15.0 | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-jemalloc:3.4.3-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-openal:3.4.3-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-opengl:3.4.3 | N（测、编、运） |
| org.lwjgl:lwjgl-opengl:3.4.3-mojang | F（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-sdl:3.4.3 | N（测、编、运） |
| org.lwjgl:lwjgl-sdl:3.4.3-mojang | F（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-shaderc:3.4.3-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-spvc:3.4.3-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-stb:3.4.3 | N（测、编、运） |
| org.lwjgl:lwjgl-stb:3.4.3-mojang | F（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-vma:3.4.3-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl-vulkan:3.4.3-mojang | F（测、编、运），N（测、编、运），共享（测、编、运） |
| org.lwjgl:lwjgl:3.4.3 | N（测、编、运） |
| org.lwjgl:lwjgl:3.4.3-mojang | F（测、编、运），共享（测、编、运） |
| org.mariadb.jdbc:mariadb-java-client:3.5.10 | 服务端（测、运） |
| org.opentest4j:opentest4j:1.3.0 | 协议（测），客户端（测），服务端（测） |
| org.osgi:org.osgi.annotation.bundle:2.0.0 | 服务端（编） |
| org.osgi:org.osgi.annotation.versioning:1.1.2 | 服务端（编） |
| org.osgi:org.osgi.resource:1.0.0 | 服务端（编） |
| org.osgi:org.osgi.service.serviceloader:1.0.0 | 服务端（编） |
| org.ow2.asm:asm-analysis:9.10.1 | F（测、编、运），共享（测、编、运），根（插件） |
| org.ow2.asm:asm-analysis:9.11 | N（测、编、运） |
| org.ow2.asm:asm-commons:9.10.1 | F（测、编、运），共享（测、编、运），根（插件） |
| org.ow2.asm:asm-commons:9.11 | N（测、编、运） |
| org.ow2.asm:asm-tree:9.10.1 | F（测、编、运），共享（测、编、运），根（插件） |
| org.ow2.asm:asm-tree:9.11 | N（测、编、运） |
| org.ow2.asm:asm-util:9.10.1 | F（测、编、运），共享（测、编、运），根（插件） |
| org.ow2.asm:asm-util:9.11 | N（测、编、运） |
| org.ow2.asm:asm:9.10.1 | F（测、编、运），共享（测、编、运），根（插件） |
| org.ow2.asm:asm:9.11 | N（测、编、运） |
| org.projectlombok:lombok:1.18.46 | F（处理器、编），N（处理器、编），共享（处理器、编），协议（处理器、编），客户端（处理器、编），服务端（处理器、编） |
| org.reactivestreams:reactive-streams:1.0.4 | 服务端（测、编、运） |
| org.slf4j:slf4j-api:1.8.0-beta4 | 根（插件） |
| org.slf4j:slf4j-api:2.0.17 | 服务端（编） |
| org.slf4j:slf4j-api:2.0.20 | F（测、编、运），N（测、编、运），共享（测、编、运），服务端（测、运） |
| org.tukaani:xz:1.8 | 根（插件） |
| org.vafer:jdependency:2.16 | 根（插件） |
| redis.clients.authentication:redis-authx-core:0.2.0 | 服务端（测、编、运） |

</details>

本地处罚库 core SHA-256 为 E0423A9898F81E200A060471E5B910B30FB2E33C8B39B5B8E2A9D2E561B95FF5，api 为 97F58AF21F901F1A2908F1F9B29F4D6AA1565D141F00F1F486C517E0526577BC。源包与本机独立项目相符。跟踪的 JAR 只有 Wrapper。

## 7. 实际构建与测试结果

全部业务实验使用临时副本和合成账号。独立数据库和 Redis 仅绑定 127.0.0.1，未复用系统服务。证书为临时生成，Gradle 外部 init 脚本把仅含临时公钥的目录置于测试类路径首位，未修改业务源文件、依赖或生产资源。故该结果验证 TLS 和主机名校验流程，未验证原证书配对私钥。

| 检查项目 | 执行方式 | 结果 | 备注 |
|---|---|---|---|
| 工作区与源码基线 | git status、rev-parse、ls-files、diff --check 及缓存区检查 | 通过 | .gitignore 有既有换行提示，未改动 |
| 干净副本构建 | JDK 25，gradlew.bat --offline clean build :irc-server:shadowJar | 通过 | 25 秒，40 个任务，35 执行、5 已满足。使用已有依赖缓存，Log4j GraalVM 元数据选项警告，未构建原生映像 |
| 默认测试门禁 | 读取 JUnit XML | 未执行 | GuestChatTest 2、SanctionsTest 3 全部因环境条件跳过。其余工程 NO-SOURCE |
| 第一次配置集成测试 | --offline -I 临时脚本 :irc-server:test --rerun-tasks | 通过 | 77 秒，5/5，0 跳过。管理员即时变更、禁言权限、游客、日志、登出、63 秒心跳、再次登录、处罚重开、到期、替换与撤销 |
| 同库短间隔重跑 | 相同 IP 与 Redis DB 0 | 失败 | 11 秒，3 通过、2 失败，均为注册期断言。P2-008 |
| 更换空 Redis DB 3 | 保留同一 SQL 实验库 | 失败 | 75 秒，聊天 2/2，处罚 2/3。故障实验占用账号 7，与第 46 行假设冲突。P2-009 |
| 最终独立对照 | 全新 SQL 库与 Redis DB 5 | 通过 | 76 秒，5/5，0 跳过，聊天 66.379 秒，处罚 2.016 秒 |
| JAR 自检 | ZIP CRC、重名、Mixin 清单、服务文件、keytool、javap | 通过 | 服务端 8228 类，Fabric 296、NeoForge 295，五个被检 JAR 均无重名或 CRC 错误。两端没有重复打入 Netty，JDBC 和 SLF4J 服务条目存在。内置回环 PEM 含 127.0.0.1，2026-12-16 至 2027-12-16 |
| 启动配置异常 | 首次 Python 子进程传空 DBPASS，Windows 未传入该变量 | 通过 | Main 第 35 行拒绝启动，约 0.41 秒退出 1。改用隔离专用用户和非空临时凭据后继续 |
| 可执行产物 | java -jar float-irc.jar，回环 39363，控制台 stop，再启动 | 通过 | 两轮启动约 1.22 秒。第一组 9.31/8.74 秒，探针借用服务端依赖导致同目录日志轮转冲突。独立客户端日志配置重测 10.15/9.60 秒，无该冲突。四次均退出 0，两个连接池均关闭 |
| 业务与并发 | 新 Fabric 包内 IRCClient，8 个并发游客和 1 个发送者，客户端 Netty 线程数设为 2 | 通过 | 重复注册、错误密码、后登录替换、5 条中文和 emoji 在 9 端按序收齐，第 6 条拒绝。登出后停机，新 NeoForge 包客户端重启后登录同一临时账号。关闭 3.5 秒后探针匹配 EventLoop 的线程数为 0。复用了服务端包提供 Netty，非完整游戏 |
| 协议与租约 | JDK 临时程序调用成品 MessageCoder、Sessions | 通过 | 733 毫秒内完成 1–256 个补充平面码点的聊天编码、长度和解码回环，100 次新旧令牌撤销验证，8 线程 32 次同桶申请恰好 5 次放行 |
| 处罚故障及精度 | 独立库中限制旧记录更新，反复重开 Sanctions | 失败 | P1-001、P2-001，约 3.4 秒 |
| Redis 断连 | 专用 39364 实例停机后执行一次控制台封禁 | 失败 | P2-004，SQL 已提交，管理反馈失败。随后 stop，约 8.3 秒 |
| 客户端静默链路 | 当前客户端源码、临时 TLS 对端 | 失败 | 50 秒无断线回调。旧成品引用旧证书路径导致前两次准备握手失败，改用当前源码后完成实验 |
| 输入规则及凭据清理 | JDK 25 合成数据、小型独立程序 | 失败 | P2-003、005、007。只记录断言结果 |
| 依赖分析 | Gradle 解析、JAR、源包、OSV 与公开公告 | 通过（取得结果） | 第 6 节，风险未清零。未安装独立 osv-scanner、Trivy、Syft 或 Grype，使用 OSV API |
| IDEA 检查 | 会话工具发现 | 无法执行 | 当前没有 IntelliJ IDEA MCP 工具入口，未声称 IDE 检查通过 |
| 游戏内 IRC 联调、生产恢复、耐久测试 | 未连接生产服务 | 未执行 | 见第 8、10 节，不据此推断线上吞吐量 |
| 频道、历史补发、标准 IRC 命令兼容 | 依据协议范围判定 | 不适用 | 项目不提供这些功能 |

测试结束后已关闭本次启动的数据库、Redis 与服务端，复核 39361–39364 无监听。测试期间个别工具定位、临时命令参数和解析锁错误已纠正。成品摘要均为本次临时构建，不指代仓库已有的历史文件。

| 产物 | SHA-256 |
|---|---|
| float-irc.jar | 653276FEDFB0B0233447F3C743EE7F95AB17C7AC4812AD9C5ED1CDFAF423831E |
| nextgen-fabric-0.0.3-SNAPSHOT.jar | 5081A1CA5D1CADDC2052EF49B0DD7178FC5A64707EA9E5676F59EC5B0EA0B74A |
| nextgen-neoforge-0.0.3-SNAPSHOT.jar | DB8C37287A858DC4E816CDFE39744D6F5D084AF05EE1F65E439B68E7B3B325DC |

## 8. 待验证风险

### [R-001] JDBC 公告及数据库链路可信性未闭环

**所属模块** 数据库与依赖

**依据** Storage.java 33–43 和 Sanctions.java 43–50 接收外部 JDBC URL。第 6 节列出 3.5.10 的 4 条公告。

**影响与证据缺口** 服务端回包解析和结果字符集路径可达，不能从代码推断数据库端可信或证书校验已上线。没有证据表明实测出现错误数据。

**建议验证** 核对生产 JDBC 身份校验和网络隔离，验证修复版的字符集、连接池、事务及断线行为，核对 Redis 访问控制和加密隧道。

### [R-002] 处罚查询与广播串行化可能放大慢库影响

**所属模块** 并发与容量

**依据** ServerMessageHandler.java 369–405、549–567 在全局锁内等待许可、查状态、同步日志、遍历发送。Sanctions.java 71、86、105 同步互斥。缓存未命中时 EntryServiceCore.java 260–266、MySQL.java 699–711、808–827 可按历史条目逐项读取。

**影响与证据缺口** 未配置明确生产容量目标。处罚池没有继承账号池的 socketTimeout，慢查询可能阻塞其他账号和 workers.close。未复现死锁或持续堆增长。

**建议验证** 确认驱动超时及最大历史规模，在隔离环境做慢库、慢写、连接抖动、停机、长稳测试，记录队列、虚拟线程、池等待、堆与尾延迟。

### [R-003] IRC 端到端验收及可重复构建证据不足

**所属模块** 交付与兼容

**依据** 两端 build.gradle.kts 从 shadowBundle 排除 Netty，编译使用游戏库。Loom、Architectury、Via 和本地处罚依赖有快照。

**影响与证据缺口** 未从空缓存和独立 Maven 仓库还原 IRC 构建。客户端类级测试未覆盖实际 IRC 登录窗口、命令输入和断线重连的完整交互。

**建议验证** 在独立构建机还原 IRC 依赖和制品，连接隔离服务端验证登录、发言、权限、登出与重连。

### [R-004] 生产恢复与敏感数据管理未验证

**所属模块** 运维

**依据** IRC.md 规定联合备份、手工迁移和目录权限。log4j2.xml 8–18 归档含账号及正文的聊天日志。

**影响与证据缺口** 未取得生产保留周期、磁盘预算、备份恢复记录、证书轮换及有效权限证据。无法确认旧处罚完整迁移或日志访问受控。

**建议验证** 用脱敏副本演练联合恢复、只读核对处罚及授权、回滚。验证最小权限、归档清理、密钥轮换、服务探针与故障告警。

### [R-005] 关键网络边界和关闭竞争缺少动态覆盖

**所属模块** 网络与生命周期

**依据** IRCWebSocket.java 23–74、ServerMessageHandler.java 294–358、Main.java 50–72。连接握手前、等待写完成和业务退出属于不同阶段。

**影响与证据缺口** 尚未完整测过分片边界、超时 ACK、慢接收端、连接上限、登录正写 Redis 时断线、控制台仍执行命令时退出及进程异常恢复。

**建议验证** 用隔离测试夹具和受控时钟覆盖边界，断言每个会话只清理一次、旧回调不改新状态、无滞留线程或资源。

### [R-006] 旧账号表是否具备 email 列待核实

**所属模块** 数据库升级

**依据** Storage.java 48–55、110 仅在表不存在时创建，注册插入 email。

**影响与证据缺口** 若旧库缺列，登录查询可能成功但新注册失败。未找到能够证明受支持旧库缺列的基线。

**建议验证** 比对实际升级来源的 DDL 和索引，在副本演练添加可空列、老用户登录与新注册。全新建库已通过。

## 9. 非阻断改进建议

### [S-001] 补充业务与资源指标

**日志与监控**　用聚合指标记录握手、在线数、队列高水位、踢出原因、续租错误和数据库等待。ServerMessageHandler.java 380–392 目前仅输出异常类或固定文本，可增加脱敏关联 ID 与分阶段错误码。

### [S-002] 固定快照和生成依赖清单

**构建**　构建时归档锁定版本、校验和及 SBOM，单独跟踪本地共享库、注解处理器和构建插件。

### [S-003] 把测试跳过数纳入发布门禁

**测试**　CI 按套件检查 XML 中实际执行数，单独显示 NO-SOURCE 和环境缺失跳过。增加 IRC 成品级冒烟任务。


## 10. 审查覆盖情况

| 模块或审查项 | 审查状态 | 验证方式 | 遗留限制 |
|---|---|---|---|
| 仓库、规范、构建及平台元数据 | 已盘点并构建 | 跟踪文件、文档、8 个 Kotlin 脚本、属性、Wrapper、产物结构 | 未从空缓存下载全套依赖，未审查用户个人运行目录 |
| irc-common | 已审查，部分实测 | 注册顺序、字段验证、状态条件编码、消息类型、256 组回环 | 未动态穷尽每个枚举、混合版本与分片组合 |
| irc-client | 已审查，部分实测 | TLS、主机名、回环公钥、Future、心跳、关闭、两客户端与静默实验 | 无真实端点、真实证书链及 GUI 联调 |
| irc-server | 已审查，部分实测 | Main、IRCServer、IRCWebSocket、ServerMessageHandler、Auth、Storage、Sessions、Moderation、Sanctions、ConsoleThread、JLineAppender 和日志配置 | 无全容量、长稳和全部受阻 I/O 时停机证据 |
| 数据库与共享库 | 已审查在用路径 | 账号、外键、管理员、唯一键、Lua、处罚 DDL、提交顺序、缓存、重启及两种故障 | 未使用的存储后端、旧客户数据库和备份内容未核实 |
| common 的 IRC 集成 | 静态及组件实验 | IRCGame、IRC 命令、登录窗口、输入长度与历史记录 | 未完成游戏内 IRC 端到端联调 |
| IRC 客户端打包 | 成品检查 | 两端包内 IRCClient 调用、回环公钥及 Netty 依赖 | 仅验证 IRC 类级行为 |
| 外部库及工具 | 部分核实 | 本地 FPT、SanctionManager、StandaloneEvent 源码与选定调用链，Loader、FML 源码，Gradle 组件图、公开资料和 OSV | 未逐行审计所有外部库、二进制或原生实现。第三方支持期、IDE 检查和生产资源不可验证 |
| 测试体系 | 已检查全部两个测试类 | 5 个方法均有断言，使用实际存储和 TLS，四轮配置运行。时间相关用例使用 sleep 1100/63000 毫秒 | 无完整 IRC 端到端测试，缺故障、旧库升级、队列边界、并发重连和容量门禁 |

### 问题复核及独立复查

- 沿 IRC 启动、注册、登录、广播、管理、掉线、停机与重启反向检查。客户端类级测试与完整 IRC 交互验收分别记录。
- 再查并发顺序。旧连接 finally 撤销和新连接签发由账号锁与值匹配保护，100 次实验没有误删新租约。管理员操作在获得双锁后再次验证，未将先前的权限检查窗口判成缺陷。尚未证明所有关闭竞争安全。
- 再查处罚链。现有替换测试只走成功分支，无法推翻旧记录更新失败的复现。到期测试仅在约 1.1 秒后检查失效，未证明之前 1 秒始终生效。故障测试中数据库写入和控制台报错可同时成立。
- 再查测试归因。第二轮的限流为预期服务行为。第三轮账号 7 的封禁由本次隔离实验产生，不能当成处罚串号。最终独立环境通过也未消除这两处用例依赖。
- 访客可收消息、切世界保留连接、注册后须登录、邀请不兑换、客户端不恢复登录均与约定一致。IRC.md 复验清单的第 4 项所称 Redis 停机后无法收发，需结合游客可接收和已在途广播理解，未据此认定所有连接必须立即断开。
- 复核日志和隐私。聊天正文写入是已声明行为。探针只断言合成密码未出现在指定日志内，无法据此保证所有异常和第三方日志。未输出口令、令牌或私钥内容。

## 11. 修复优先级

1. **优先处理处罚一致性与断线恢复。** P1-001、P2-001、P2-002 涉及共享库和表结构，先备份、去重并制定兼容迁移，再验证事务、时间精度与审计。P1-002 可并行修复，验证静默断线后能自动重连。
2. **修复凭据清理与管理反馈。** P2-003、P2-004 分别处理临时数组和部分提交，确保管理员能区分处罚结果与会话清理结果。
3. **统一 IRC 输入与回归测试。** 联合验证 P2-005 至 P2-007 的命令长度、认证参数历史和空白校验。P2-008、P2-009 的测试隔离修复可同步开展，须在全量回归前完成。
4. **独立复验环境与依赖。** 查清 R-001 至 R-005，按旧库来源处理 R-006，完成 IRC 端到端验收、持续运行和回滚演练。

## 12. 上线前检查清单

- [x] 已确认 Git 版本、既有改动、模块关系、依赖来源和当前构建产物。
- [x] JDK 25 临时干净源码副本在本机依赖缓存下构建成功。
- [x] 隔离 TLS 服务端启动、注册、登录、广播、限流、替换、登出、正常 stop 和重启已验证。
- [x] 全新隔离环境 5 项现有测试均执行且通过，另行保存重跑失败结论。
- [ ] P0、P1、P2、P3 分别清零，每项均有对应回归结果。
- [ ] 游戏内 IRC 登录、发言、管理命令、登出、重连和敏感参数历史隔离通过验收。
- [ ] 处罚替换具备事务和故障恢复保障，时长、撤销审计、部分失败反馈均正确。
- [ ] 多轮运行、并发、依赖异常、静默断链、异步关闭和长期资源测试通过。
- [ ] IRC 私钥权限、日志权限、证书、SQL 和 Redis 链路、依赖公告及支持期核实完成。
- [ ] 生产容量目标、监控阈值、备份恢复、旧库升级及回滚演练验收通过。
- [ ] 可重复构建、测试执行数门禁、部署资源及最终版本摘要复核完成。

## 13. 最终裁决

**❌ 禁止上线。** IRC 范围内 P1-001 至 P1-002、P2-001 至 P2-009 共 11 项缺陷尚未修复，涉及处罚持久化与审计、连接恢复、凭据清理、管理反馈、IRC 输入校验和测试隔离。R-001 至 R-005 另有数据库链路、容量、交付、恢复和网络生命周期方面的关键证据缺口。旧库升级时还须确认 R-006。S 类建议不计入阻断。
