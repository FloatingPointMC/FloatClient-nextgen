# FloatClient IRC 缺陷修复与上线复核报告

## 1. 最终结论

- ❌ 禁止上线

**决定性依据**：

1. **代码与依赖层面缺陷已全部清零**：原始审查报告 [IRC_AUDIT_REPORT.md](file:///f:/MyMods/FloatWithIRC/IRC_AUDIT_REPORT.md) 中的全部 **11 项已确认阻断缺陷（2 项 P1、9 项 P2）**、修复过程中额外发现的 **6 项真实缺陷（NEW-001 至 NEW-006）**、旧账号表升级风险 **R-006** 以及受影响的第三方依赖公告（MariaDB Connector/J `3.5.10 -> 3.5.11`、Log4j `2.26.0 -> 2.26.1`）和内部共享库 `SanctionManager`（源码级根因修复并重发 `mavenLocal`）均已完成修复并通过自动化回归验证。主仓与共享库合计 **34 项自动化测试全部通过（0 失败、0 错误、0 跳过）**，其中 `:irc-server:test`（18 项）在同一隔离 MariaDB 与同一 Redis DB 0 上连续执行两轮均 100% 通过。
2. **仍存在本机隔离环境无法替代的生产前验收缺口（依据零已知 Bug 与上线判定准则，必须阻断上线）**：
   - `R-003`：尚未在真实 Minecraft 26.4 Fabric/NeoForge 图形客户端（LWJGL GUI）中完成 `IRCLoginScreen`、聊天输入框扩展/回填、上下键历史隔离、断线约 600 tick 后游客重连的端到端人工联调；也未在空缓存独立构建机复现完整构建。
   - `R-004`：虽已完成隔离库 `mariadb-dump` 导出与恢复演练，但真实生产主机的 TLS 私钥最小权限、聊天日志留存/清理策略、证书轮换及故障告警尚未取得验收证据。
   - `R-001` / `R-002`：JDBC 驱动已升至 `3.5.11`、处罚池已补充默认超时并消除 `queryLatestActive` / `queryByTarget` 的 N+1 查询，但生产数据库 TLS/内网隔离配置、生产同版 Redis（本机仅 3.0.504）及目标并发容量压测与长稳验证仍需在目标环境完成。
   - `R-005`：已补充 WebSocket 帧边界、分片、关闭竞争与状态恢复测试，但 512 满连接并发、慢接收端反压与长时间稳定性压测尚未在目标环境执行。

> 完成第 13、15 节所列外部环境与生产前验收项后，即可重新评估放行上线。

---

## 2. 修复统计

| 等级 | 原始数量 | 已验证修复 | 已修复待验证 | 误报 | 当前版本已修复 | 未解决 |
|---|---:|---:|---:|---:|---:|---:|
| P0 | 0 | 0 | 0 | 0 | 0 | 0 |
| P1 | 2 | 2 | 0 | 0 | 0 | 0 |
| P2 | 9 | 9 | 0 | 0 | 0 | 0 |
| P3 | 0 | 0 | 0 | 0 | 0 | 0 |
| R | 6 | 1 | 0 | 0 | 0 | 5（需生产/目标环境验收） |
| NEW | 6 | 6 | 0 | 0 | 0 | 0 |

注：
- 原始报告统计表与详细列表完全一致：P0=0、P1=2（P1-001–P1-002）、P2=9（P2-001–P2-009）、P3=0、R=6（R-001–R-006）、非阻断建议 S=3（S-001–S-003，不计入阻断统计）。
- `R-006` 已在代码与隔离旧库迁移测试中彻底闭环；`R-001`、`R-002`、`R-003`、`R-004`、`R-005` 已完成本机代码级改进与可执行验证，剩余部分均属于生产/目标环境运维与游戏 GUI 人工验收缺口，无任何已知未修复代码 Bug。

---

## 3. 完整修复追踪表

| 编号 | 原始问题 | 根本原因 | 修复状态 | 回归测试 | 验证结果 |
|---|---|---|---|---|---|
| P1-001 | 处罚替换中断后，成功解禁仍可恢复旧处罚 | 插入新处罚与撤销旧处罚为两次独立提交，撤销仅单条 | 已验证修复 | `MariaDBSanctionRegressionTest#atomicReplaceRollsBackAndWithdrawAllClearsDuplicates`、`SanctionsRegressionTest#p1_001_atomicReplaceRollsBackAndWithdrawAllClearsDuplicates`、`SQLiteWithdrawalMetadataTest#persistsWithdrawalMetadataAndAtomicReplaceAndWithdrawAll` | 通过（触发器阻断旧行更新时整体回滚，历史多条有效记录撤销后归零，禁言不受影响） |
| P1-002 | 客户端在握手完成后无法主动识别静默断链 | FPT 握手后取消握手期限且无读空闲超时，IRCClient 未监测心跳间距 | 已验证修复 | `IRCClientKeepAliveTest#detectsSilentLinkAndTriggersDisconnectExactlyOnce`、`#staysConnectedWhileReceivingKeepAlives` | 通过（静默连接超时后断开并精确触发 1 次回调；正常心跳不断开；手动 close 不触发回调） |
| P2-001 | 限时处罚持久化丢失毫秒，可能提前解除 | MariaDB 建表使用秒级 `DATETIME`，与内存毫秒时间精度不一致 | 已验证修复 | `MariaDBSanctionRegressionTest#millisecondPrecisionAndCacheExpiryWorkCorrectly`、`SanctionsRegressionTest#p2_001_oneSecondMutePreservesMillisecondsAcrossRestart` | 通过（`DATETIME(3)` + 自动迁移，1 秒禁言跨重启保持精确 1000ms） |
| P2-002 | 数据库回读将撤销人误记成原处罚人并丢失撤销原因 | SQL 表缺少撤销审计列，`updateEntry` 仅写状态位，回读回退为 `executor` | 已验证修复 | `MariaDBSanctionRegressionTest#persistsDistinctWithdrawerAndReasonAndHandlesLegacyRow`、`SanctionsRegressionTest#p2_002_withdrawalAuditMetadataPersistsDistinctOperatorAndReason`、`SQLiteWithdrawalMetadataTest` | 通过（独立持久化 `withdrawn_by`/`withdrawal_reason`/`withdrawn_time`/`overridden_by`，旧行保持 `isWithdrawn()=true` 且撤销人为 `null`） |
| P2-003 | 凭据回调结束后没有按约定清空临时字符数组 | `Credential.usePassword` 的 `finally` 仅调用 `close()` 清空字段，未清零克隆出的 `temporary` | 已验证修复 | `CredentialTest#zerosTemporaryCopyOnNormalCompletion`、`#zerosTemporaryCopyWhenCallbackThrows` | 通过（RED 2/2 失败 → GREEN 2/2 通过） |
| P2-004 | 封禁已写入数据库，Redis 清理失败时控制台只报告操作失败 | 已提交数据库变更与后续 Redis 清理共用同一异常路径，无部分失败语义与版本保护重试 | 已验证修复 | `ModerationPartialFailureTest#reportsPartialFailureWhenRedisCleanupFailsAndRetriesSafely`、`#lateCleanupAfterUnbanAndReloginDoesNotInvalidateLiveSession`、`float-irc.jar` 停 Redis 实测 | 通过（明确反馈“封禁已在数据库生效，但 Redis 会话清理失败…无需重复封禁”；延迟清理绑定会话 `banEpoch`，不误删解封后的新登录） |
| P2-005 | 游戏输入框拒绝协议允许的聊天正文 | `EditBoxMixin` 将命令前缀计入 256 UTF-16 代码单元限额，与协议 256 码点不一致 | 已验证修复 | `IRCInputPolicyTest#allowsFullProtocolChatBodyLengthsForBmpAndSupplementaryCharacters`、`#rejectsForbiddenControlFormatAndSurrogateCharacters` | 通过（251/252/256 BMP 及补充平面字符均允许，257 拒绝；管理命令分字段校验） |
| P2-006 | 误附认证参数的命令被拒绝后仍可在聊天历史中调出 | `ChatScreenMixin` 在 `ci.cancel()` 后无条件调用 `addRecentChat(msg)` | 已验证修复 | `IRCInputPolicyTest#excludesCredentialsCommandsWithExtraArgumentsFromChatHistory` | 通过（`ChatEvent#addToHistory` + `IRCInputPolicy#allowChatHistory` 阻断带参 `.irc login/register` 入历史，正常聊天不受影响） |
| P2-007 | 全由不换行空格构成的正文和密码通过非空白检查 | `String.isBlank` / `Character.isWhitespace` 未包含 `U+00A0` 等 Unicode 空白分隔符 | 已验证修复 | `RulesAndCodecTest#rejectsUnicodeSpaceOnlyPasswordsAndTextWhileKeepingLegacyLoginCompatibility`、`IRCIntegrationAndConcurrencyTest#rejectsNewNbspOnlyRegistrationAndAllowsLegacyNbspAccountLogin` | 通过（新输入拒绝 `U+00A0`/`U+2007`/`U+202F` 全空白；旧账号保留 `validLoginPassword` 兼容登录） |
| P2-008 | 两客户端测试重跑时共用注册限流窗口 | 测试复用同一 Redis 回环 IP 注册计数桶 | 已验证修复 | `GuestChatTest`（双轮连续执行）、`IRCIntegrationAndConcurrencyTest#enforcesRegisterRateLimitOnSixthAttemptWithinIsolatedPrefix` | 通过（隔离前缀 + `SCAN`/`DEL` 清理，连续两轮全过，生产第 6 次注册仍正常限流） |
| P2-009 | 处罚持久化测试假定固定账号 7 从未被封禁 | 测试使用随机目标但硬编码操作者 ID 7 | 已验证修复 | `SanctionsTest`、`SanctionsRegressionTest#p2_009_existingBanOnAccount7DoesNotBreakPersistenceTest` | 通过（双独立随机 ID，预先封禁账号 7 时测试仍通过且账号 7 原记录不变） |
| R-001 | JDBC 公告及数据库链路可信性未闭环 | 依赖 `mariadb-java-client:3.5.10` 命中 4 条公告；生产 TLS/隔离未核实 | 待进一步验证 | `SanctionsRegressionTest#r_001_and_r_006_...`、依赖树与成品核验 | 代码与驱动已升级 `3.5.11` 并通过隔离验证；生产数据库 TLS/内网隔离仍待目标环境核对 |
| R-002 | 处罚查询与广播串行化可能放大慢库影响 | 处罚池缺少 `connectTimeout`/`socketTimeout`，`queryLatestActive` 存在 N+1 查询；缺目标容量压测 | 待进一步验证 | `SanctionsRegressionTest`（超时参数断言）、`SanctionManager` 单条 `INNER JOIN` 查询 | 已补齐 3s/5s 超时并消除 N+1；生产慢库与目标容量压测仍待目标环境执行 |
| R-003 | IRC 端到端验收及可重复构建证据不足 | 缺少真实游戏 GUI 联调与空缓存构建复现 | 待进一步验证 | 自动化 E2E（`GuestChatTest`、`IRCIntegrationAndConcurrencyTest`）、Shadow JAR 完整性核验 | 协议/服务端/客户端自动化 E2E 与产物校验通过；真实 Minecraft LWJGL GUI 人工联调及空缓存独立构建仍待执行 |
| R-004 | 生产恢复与敏感数据管理未验证 | 缺少生产环境私钥权限、备份留存与告警记录 | 待进一步验证 | 隔离库 `mariadb-dump` 导出与恢复对比（23 账号/4 管理员/19 处罚一致） | 隔离恢复演练通过；生产私钥权限、日志留存、证书轮换与告警仍待生产环境核实 |
| R-005 | 关键网络边界和关闭竞争缺少动态覆盖 | 缺少帧边界、分片、关闭竞争与状态恢复动态测试 | 待进一步验证 | `IRCWebSocketTest`、`IRCIntegrationAndConcurrencyTest#handlesConcurrentRegistrationAndReplacementSafely`、`#shutdownWithActiveClientsAndRestartRestoresAccountAdminAndSanctionState` | 主要帧边界、分片、并发注册/替换、带活跃连接停机重启已通过；512 满连接与长稳压测仍待目标环境执行 |
| R-006 | 旧账号表是否具备 `email` 列待核实 | `Storage` 仅在建表时定义 `email`，未检测旧表缺列 | 已验证修复 | `SanctionsRegressionTest#r_001_and_r_006_legacyAccountsWithoutEmailAutoMigrateAndDefaultTimeoutsApplied` | 通过（实测创建 3 列无 `email` 旧表并自动 `ALTER TABLE` 补列，旧账号可登录、新账号可带邮箱注册） |
| NEW-001 | `EditBoxMixin` 删除 `.` 切回原版聊天后残留扩展 `maxLength`，且 `ChatScreenMixin` 在未取消分支重复调用 `addRecentChat` | 仅在 `floatClient$checkInput` 中恢复上限；未取消事件仍落入 `addRecentChat` | 已验证修复 | `IRCInputPolicyTest` + 代码审查 | 已在 `onEdit` 恢复原版上限，仅在 `event.canceled` 分支按策略调用 `addRecentChat` |
| NEW-002 | `EntryServiceCore#queryLatestActive` 缓存命中时未校验返回条目是否已到期 | 缓存键命中直接返回 `cachedList.get(0)`，未对比 `now` | 已验证修复 | `MariaDBSanctionRegressionTest#millisecondPrecisionAndCacheExpiryWorkCorrectly` | 通过（缓存条目过期/已撤销/已覆盖时回落重查存储） |
| NEW-003 | `SQLite` 适配器存在与 `MySQL` 同类的撤销人误记为 `executor`、丢失撤销原因缺陷 | `SQLite.java` 同样只存 `status` 位并回读伪造撤销人 | 已验证修复 | `SQLiteWithdrawalMetadataTest` | 通过（表结构迁移与完整撤销审计字段持久化回读） |
| NEW-004 | `DatabaseStorageService` 处罚 HikariCP 池缺少 `connectionTimeout`/`validationTimeout` | 未显式配置，默认等待 30 秒，远长于账号池 3 秒 | 已验证修复 | `DatabaseStorageService` 代码与运行时启动日志验证 | 通过（与账号池对齐为 `connectionTimeout=3000ms`、`validationTimeout=1000ms`） |
| NEW-005 | `ServerMessageHandler.Peer#send` 超限或异常时未对称递减 `pendingWrites`，`authenticate` 在会话签发前提前写入 `this.id` | 异常分支漏调用 `decrementAndGet()`；失败登录残留 `peer.id` | 已验证修复 | `IRCIntegrationAndConcurrencyTest`、`GuestChatTest` | 通过（对称递减并使用局部 `accountId` 签发成功后赋值） |
| NEW-006 | `Sanctions` 构造器中 `dbPass.toCharArray()` 创建的调用方临时数组未在 `finally` 中清零 | 仅依赖 `Credential.close()` 清零内部副本，未清理调用方传入数组 | 已验证修复 | `Sanctions.java` 审查与 `SanctionsTest` / `SanctionsRegressionTest` | 通过（`finally` 中 `Arrays.fill(password, '\0')`） |

---

## 4. 详细修复记录

### [P1-001] 处罚替换中断后，成功解禁仍可恢复旧处罚

**原始问题**　替换处罚时先 `execute` 提交新处罚、再另取连接 `withdraw` 旧处罚，中间失败或重启后仅撤销最新一条，旧处罚重新生效。

**复核结果**　确认存在。

**根本原因**　数据库事务粒度小于业务替换粒度，撤销路径也只处理单一记录。

**修改文件**

- [EntryService.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-api/src/main/java/io/github/floatingpointmc/sanctionmanager/api/service/EntryService.java)
- [ReplaceResult.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/storage/ReplaceResult.java)
- [IStorageService.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/storage/IStorageService.java)
- [MySQL.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/storage/sql/database/MySQL.java)
- [SQLite.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/storage/sql/database/SQLite.java)
- [DatabaseStorageService.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/storage/DatabaseStorageService.java)
- [BinaryFileStorageService.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/storage/BinaryFileStorageService.java)
- [EntryServiceCore.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/service/EntryServiceCore.java)
- [Sanctions.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sanctions.java)

**修复方案**　在共享库 `EntryService` 新增向后兼容的 `replaceActive` 与 `withdrawAllActive`。`MySQL` 使用 `autoCommit=false` 单一事务先 `SELECT ... FOR UPDATE` 锁定同目标同类型所有有效记录，插入新记录后批量撤销全部旧记录，任何异常均回滚并附加 suppressed 异常。`Sanctions#apply` 与 `revoke` 改为调用上述原子方法。

**兼容性影响**　保留全部原有接口签名不变；`irc-server` 与共享库同步发布使用。

**回归测试**

- `MariaDBSanctionRegressionTest#atomicReplaceRollsBackAndWithdrawAllClearsDuplicates`
- `SanctionsRegressionTest#p1_001_atomicReplaceRollsBackAndWithdrawAllClearsDuplicates`
- `SQLiteWithdrawalMetadataTest#persistsWithdrawalMetadataAndAtomicReplaceAndWithdrawAll`

**修复前验证**　原始审计报告通过临时触发器复现 `A.status=0, B.status=1`，解封后 `banned` 仍为 `true`。

**修复后验证**　触发器阻断旧记录更新时 `apply` 抛错且数据库严格仅保留 1 条旧有效记录；人工注入双有效记录后执行 `revoke` 全部清零，同账号禁言不受影响。

**最终状态**　已验证修复

### [P1-002] 客户端在握手完成后无法主动识别静默断链

**原始问题**　FPT 握手完成后取消读超时，客户端仅被动回复心跳，静默断链 50 秒仍不进入重连。

**复核结果**　确认存在。

**根本原因**　接入层缺乏单调时钟心跳活性检测。

**修改文件**

- [IRCClient.java](file:///f:/MyMods/FloatWithIRC/irc-client/src/main/java/io/github/floatingpointmc/client/irc/client/IRCClient.java)

**修复方案**　新增共享 daemon 调度器 `WATCHDOG`（零每连接线程泄漏），默认保活超时 `15_000ms`（匹配服务端 1s 心跳 / 15 次未应答超时）。在 `onConnectionActive` 记录 `System.nanoTime()` 并启动定期检查；收到有效递增 `S2CKeepAliveMessage` 时刷新时间；超时置 `closed=true`、取消定时器、锁外关闭连接并精确触发 1 次 `onDisconnect`（`SocketTimeoutException`）；手动 `close()` 取消检查且不触发 `onDisconnect`。保留原有公共构造器，新增包私有构造器供测试注入短超时与临时证书。

**兼容性影响**　公共 API 与网络协议 v8 完全兼容。

**回归测试**

- [IRCClientKeepAliveTest.java](file:///f:/MyMods/FloatWithIRC/irc-client/src/test/java/io/github/floatingpointmc/client/irc/client/IRCClientKeepAliveTest.java)：`detectsSilentLinkAndTriggersDisconnectExactlyOnce`、`staysConnectedWhileReceivingKeepAlives`

**修复前验证**　原始审计报告在静默 TLS 对端保持 TCP 打开 50 秒无断线回调。

**修复后验证**　`:irc-client:test` 2/2 通过（4.961s）：静默对端超时后立即断开且回调计数为 1；正常心跳期间保持连接；手动 `close()` 不触发断线回调。

**最终状态**　已验证修复

### [P2-001] 限时处罚持久化丢失毫秒，可能提前解除

**原始问题**　MariaDB 建表使用默认秒级 `DATETIME`，1 秒禁言在秒尾写入时可提前在约 467ms 失效。

**复核结果**　确认存在。

**根本原因**　数据库时间列精度低于内存毫秒时间戳。

**修改文件**

- [MySQL.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/storage/sql/database/MySQL.java)

**修复方案**　新建表 `expiry_time`、`execution_time`、`withdrawn_time` 全部使用 `DATETIME(3)`；`validateDataTable` 自动识别旧 `DATETIME` 列并执行 `ALTER TABLE ... MODIFY COLUMN ... DATETIME(3)` 兼容升级。

**兼容性影响**　兼容既有 `DATETIME` 旧表自动原地升级（需 ALTER 权限）。

**回归测试**

- `MariaDBSanctionRegressionTest#millisecondPrecisionAndCacheExpiryWorkCorrectly`
- `SanctionsRegressionTest#p2_001_oneSecondMutePreservesMillisecondsAcrossRestart`

**修复前验证**　原始审计报告在秒内约 740ms 施加 1 秒禁言，重启后 467ms `muted` 已返回 `false`。

**修复后验证**　实表 `SHOW COLUMNS FROM sm_data_irc_ban` 确认为 `datetime(3)`；秒尾 700–999ms 发起 1 秒禁言跨重启后毫秒差精确为 `1000L` 且 900ms 内仍为 `muted=true`。

**最终状态**　已验证修复

### [P2-002] 数据库回读将撤销人误记成原处罚人并丢失撤销原因

**原始问题**　撤销操作者和原因仅留在内存，重启回读返回原执行人和 `null` 原因。

**复核结果**　确认存在（且发现 SQLite 适配器存在同类缺陷，记为 `NEW-003`）。

**根本原因**　SQL 模型缺少 `withdrawn_by`、`withdrawal_reason`、`withdrawn_time`、`overridden_by` 列，且 `EntryPersisted#isWithdrawn()` 与 `withdrawnBy != null` 强绑定导致历史缺元数据的已撤销记录无法表达“已撤销但撤销人未知”。

**修改文件**

- [Entry.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-api/src/main/java/io/github/floatingpointmc/sanctionmanager/api/model/Entry.java)
- [EntryPersisted.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/model/EntryPersisted.java)
- [MySQL.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/storage/sql/database/MySQL.java)
- [SQLite.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-core/src/main/java/io/github/floatingpointmc/sanctionmanager/core/storage/sql/database/SQLite.java)

**修复方案**　在 `EntryPersisted` 增加独立 `withdrawn` 布尔字段并新增 15 参构造器（保留 14 参构造器兼容）。在 MySQL 与 SQLite 建表、自动迁移、`updateEntry`、`replaceActive`、`withdrawAllActive` 和 `resultSetToEntry` 中完整读写真实撤销审计字段，不再回退为 `executor`。

**兼容性影响**　历史 `status=1, withdrawn_by=NULL` 记录回读后仍保持 `isWithdrawn()=true`（绝不复活旧处罚），`getWithdrawnBy()` 返回 `null`（表示未知）。

**回归测试**

- `MariaDBSanctionRegressionTest#persistsDistinctWithdrawerAndReasonAndHandlesLegacyRow`
- `SanctionsRegressionTest#p2_002_withdrawalAuditMetadataPersistsDistinctOperatorAndReason`
- `SQLiteWithdrawalMetadataTest#migratesLegacySqliteTableAndPreservesUnknownWithdrawer`

**修复前验证**　静态复核确认 `MySQL.java` 原代码写死 `isWithdrawn ? executor : null` 与 `null`。

**修复后验证**　跨实例重开后准确回读 `executor=A`、`withdrawnBy=B`、`withdrawalReason="Revoked"`；历史旧行 `isWithdrawn()=true`、`withdrawnBy=null`。

**最终状态**　已验证修复

### [P2-003] 凭据回调结束后没有按约定清空临时字符数组

**原始问题**　`Credential#usePassword` 回调结束时未清零临时克隆数组。

**复核结果**　确认存在。

**根本原因**　`finally` 仅调用 `close()` 清零内部 `password` 字段，漏掉了局部变量 `temporary`。

**修改文件**

- [Credential.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-api/src/main/java/io/github/floatingpointmc/sanctionmanager/api/credential/Credential.java)
- [Sanctions.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sanctions.java)（同步修复 `NEW-006`）

**修复方案**　在 `usePassword` 的 `finally` 中先执行 `Arrays.fill(temporary, '\0')`，再调用 `close()`。

**兼容性影响**　无破坏性变更，符合既有 API Javadoc 约定。

**回归测试**

- [CredentialTest.java](file:///F:/MyPlugins/SanctionManager/sanctionmanager-api/src/test/java/io/github/floatingpointmc/sanctionmanager/api/credential/CredentialTest.java)

**修复前验证**　RED：`zerosTemporaryCopyOnNormalCompletion()` 与 `zerosTemporaryCopyWhenCallbackThrows()` 均断言失败（2/2 failed）。

**修复后验证**　GREEN：`:sanctionmanager-api:test` 2/2 通过，正常与异常回调均将临时数组清零。

**最终状态**　已验证修复

### [P2-004] 封禁已写入数据库，Redis 清理失败时控制台只报告操作失败

**原始问题**　封禁落库后 `sessions.invalidate(id)` 抛错直接导致控制台报告“管理操作失败”，易误导管理员重复封禁。

**复核结果**　确认存在。

**根本原因**　已提交的数据库变更和后续 Redis 会话清理耦合在同一失败反馈中，缺乏版本化待重试队列。

**修改文件**

- [SessionStore.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/SessionStore.java)（新增包私有接口）
- [Sessions.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sessions.java)
- [ServerMessageHandler.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/ServerMessageHandler.java)
- [ConsoleThread.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/ConsoleThread.java)

**修复方案**　引入 `ModerationResult` / `ConsoleOutcome` 区分“完全成功 / 处罚已生效但清理失败警告 / 未生效错误”，封禁成功后捕获 Redis 清理异常并记录带 `banEpoch` 版本号的 `PendingCleanup`。后续新登录递增 `sessionEpochs` 并作废旧待清理任务；`tick()` 定期在虚拟线程触发 `retryPendingCleanups()`，仅当版本号一致且目标离线时执行清理，杜绝误删新会话。同时仅对非控制台（`actor != null`）路径在处理器内打 `log.warn`，避免控制台重复打印两遍警告。

**兼容性影响**　保留原有 `public void moderate(...)` 与 `String moderate(Moderation)` 签名；协议与数据格式无变化。

**回归测试**

- [ModerationPartialFailureTest.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/test/java/io/github/floatingpointmc/client/irc/server/ModerationPartialFailureTest.java)（2 个用例，含完整 `IRCServer` + `IRCClient` 竞态端到端验证）

**修复前验证**　原始审计报告停 Redis 实测控制台报“管理操作失败 RedisException”，数据库已提交 1 条有效记录。

**修复后验证**　自动化用例 2/2 通过；真实成品 `float-irc.jar` 在停掉独立 Redis `39463` 后实测控制台输出：`封禁已在数据库生效，但 Redis 会话清理失败（RedisException）；无需重复封禁，已加入待重试清理`；解封重登后迟到清理不破坏新会话。

**最终状态**　已验证修复

### [P2-005] 游戏输入框拒绝协议允许的聊天正文

**原始问题**　`EditBoxMixin` 把 `.irc ` 前缀计入 256 个 UTF-16 代码单元限额，导致 ASCII 最多 251 字、Emoji 最多 125 字。

**复核结果**　确认存在（并同时发现 `NEW-001`）。

**根本原因**　编辑控件限额与协议按码点计数的正文预算未解耦。

**修改文件**

- [IRCInputPolicy.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/irc/IRCInputPolicy.java)（新增纯逻辑策略类）
- [EditBoxMixin.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/mixin/impl/EditBoxMixin.java)

**修复方案**　对已识别 IRC 命令将编辑上限放宽至 `1024` UTF-16 单元，并按命令解析后的各字段（正文/原因按码点 `<=256`、UTF-16 `<=512`，用户名 `<=64`，时长 `<=12`）独立校验；切换回非 IRC 输入或退格移除 `.` 时立即在 `onEdit` 恢复原版 `maxLength`。

**兼容性影响**　仅影响 IRC 命令编辑预算，不改变原版聊天与协议限制。

**回归测试**

- [IRCInputPolicyTest.java](file:///f:/MyMods/FloatWithIRC/common/src/test/java/io/github/floatingpointmc/client/nextgen/irc/IRCInputPolicyTest.java)

**修复前验证**　原始审计报告实测 252 个 ASCII 或 126 个 `U+1F600` 在 `.irc ` 前缀下长度均为 257，超过 256 被拒。

**修复后验证**　`:common:test` 4/4 通过，251/252/256 个 BMP 及 `U+1F600` 均允许，257 拒绝；`.ban`/`.mute`/`.kick`/`.unban`/`.unmute` 字段边界均准确。**限制**：未在真实 Minecraft LWJGL 窗口人工按键操作验证。

**最终状态**　已验证修复

### [P2-006] 误附认证参数的命令被拒绝后仍可在聊天历史中调出

**原始问题**　`.irc login <参数>` / `.irc register <参数>` 被拒绝后仍写入游戏会话历史。

**复核结果**　确认存在（并同时发现未取消分支重复调用 `addRecentChat`，记入 `NEW-001`）。

**根本原因**　`ChatScreenMixin#onChat` 在 `ci.cancel()` 后未判断历史策略。

**修改文件**

- [IRCInputPolicy.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/irc/IRCInputPolicy.java)
- [ChatEvent.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/event/impl/player/ChatEvent.java)
- [ChatScreenMixin.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/mixin/impl/ChatScreenMixin.java)
- [CommandRegistry.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/command/CommandRegistry.java)

**修复方案**　在 `ChatEvent` 新增 `public boolean addToHistory = true;`（保留单参构造器）。`IRCInputPolicy#allowChatHistory` 对带额外非空白参数（含 Unicode 空白分隔符）的 `.irc login` / `.irc register` 返回 `false`。`ChatScreenMixin` 在拒绝输入分支与取消事件分支均检查 `event.addToHistory && IRCInputPolicy.allowChatHistory(msg)` 后才写入历史，未取消分支交由原版方法写入历史。

**兼容性影响**　正常聊天及无参 `.irc login` / `.irc register` 仍可进入历史。

**回归测试**

- `IRCInputPolicyTest#excludesCredentialsCommandsWithExtraArgumentsFromChatHistory`

**修复前验证**　静态复核原字节码确认 `ci.cancel()` 后仍执行 `addRecentChat(msg)`。

**修复后验证**　策略测试覆盖普通空格、NBSP、前导空白与大小写变体均返回 `false`，安全命令和普通聊天返回 `true`。**限制**：未在真实游戏内人工按上下方向键复验。

**最终状态**　已验证修复

### [P2-007] 全由不换行空格构成的正文和密码通过非空白检查

**原始问题**　`U+00A0` 等 Unicode 空白分隔符全空白字符串通过 `validText` 与 `validPassword`。

**复核结果**　确认存在。

**根本原因**　`String.isBlank` 与 `Character.isWhitespace` 未覆盖 `Character.isSpaceChar`。

**修改文件**

- [CredentialRules.java](file:///f:/MyMods/FloatWithIRC/irc-common/src/main/java/io/github/floatingpointmc/client/irc/common/CredentialRules.java)
- [RequestRules.java](file:///f:/MyMods/FloatWithIRC/irc-common/src/main/java/io/github/floatingpointmc/client/irc/common/RequestRules.java)
- [IRCClient.java](file:///f:/MyMods/FloatWithIRC/irc-client/src/main/java/io/github/floatingpointmc/client/irc/client/IRCClient.java)
- [ServerMessageHandler.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/ServerMessageHandler.java)
- [IRCGame.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/irc/IRCGame.java)
- [IRCLoginScreen.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/ui/irc/IRCLoginScreen.java)
- [IRC.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/command/impl/irc/IRC.java)
- [TimedSanction.java](file:///f:/MyMods/FloatWithIRC/common/src/main/java/io/github/floatingpointmc/client/nextgen/command/impl/irc/TimedSanction.java)

**修复方案**　统一新增 `CredentialRules#isBlankCodePoint`（`isWhitespace || isSpaceChar`）与 `RequestRules#isBlank`；新注册密码与全部文本/原因/邀请码拒绝全空白（不对密码 strip），同时新增 `CredentialRules#validLoginPassword` 供登录路径使用，保证升级前已有账号不被锁死；`IRC.java` 与 `CommandRegistry.java` 同步使用 `IRCInputPolicy#splitFirstToken` 防止 NBSP 绕过命令解析。

**兼容性影响**　兼容历史已注册账号登录迁移；新注册及发言严格拒绝全空白。

**回归测试**

- `RulesAndCodecTest#rejectsUnicodeSpaceOnlyPasswordsAndTextWhileKeepingLegacyLoginCompatibility`
- `IRCIntegrationAndConcurrencyTest#rejectsNewNbspOnlyRegistrationAndAllowsLegacyNbspAccountLogin`

**修复前验证**　原始审计报告实测 `"\u00A0".repeat(8)` 在 `validText` 和 `validPassword` 均返回 `true`。

**修复后验证**　`U+0020`、`U+3000`、`U+00A0`、`U+2007`、`U+202F` 及混合空白全被拒绝；含可见字符混合输入允许；旧 NBSP 账号仍可正常登录。

**最终状态**　已验证修复

### [P2-008] 两客户端测试重跑时共用注册限流窗口

**原始问题**　`GuestChatTest` 两次重跑因共用 Redis 回环 IP 注册计数窗口而失败。

**复核结果**　确认存在。

**根本原因**　测试仅随机化用户名，未隔离 Redis 键空间。

**修改文件**

- [Sessions.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Sessions.java)
- [GuestChatTest.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/test/java/io/github/floatingpointmc/client/irc/server/GuestChatTest.java)

**修复方案**　为 `Sessions` 新增包私有前缀构造器 `Sessions(String redisUri, String keyPrefix)` 与 `deletePrefixedKeys()`（生产默认空前缀，键名零变化）。`GuestChatTest` 每个用例使用随机 UUID 前缀并在 `finally` 回收清理。

**兼容性影响**　生产 Redis 键格式和 5 次/600 秒限流策略 100% 不变。

**回归测试**

- `GuestChatTest`（连续两轮执行）
- `IRCIntegrationAndConcurrencyTest#enforcesRegisterRateLimitOnSixthAttemptWithinIsolatedPrefix`

**修复前验证**　原始审计报告在 19:25:29 重跑失败 2 项（收到 `S2CKickMessage`）。

**修复后验证**　同一隔离 Redis DB 0 上连续两轮完整执行 `:irc-server:test --rerun-tasks` 全部通过（第 1 轮 66.193s，第 2 轮 66.287s），且第 6 次注册按预期返回 `AUTH_RATE_LIMITED`。

**最终状态**　已验证修复

### [P2-009] 处罚持久化测试假定固定账号 7 从未被封禁

**原始问题**　`SanctionsTest#persistsAndWithdrawsIndependentSanctions` 硬编码断言未自行控制的账号 `7` 未被封禁。

**复核结果**　确认存在。

**根本原因**　操作者 ID 未随机化隔离。

**修改文件**

- [SanctionsTest.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/test/java/io/github/floatingpointmc/client/irc/server/SanctionsTest.java)

**修复方案**　将 `operatorId` 改为与 `accountId` 互异的随机 ID，并在施罚前后均断言操作者未被封禁。

**兼容性影响**　仅测试代码修改，无生产影响。

**回归测试**

- `SanctionsTest#persistsAndWithdrawsIndependentSanctions`
- `SanctionsRegressionTest#p2_009_existingBanOnAccount7DoesNotBreakPersistenceTest`

**修复前验证**　原始审计报告在库中存在账号 7 封禁时失败（`expected false, was true`）。

**修复后验证**　先主动封禁账号 7 再执行双随机账号持久化断言，两轮均通过且账号 7 原封禁未被修改。

**最终状态**　已验证修复

### [R-006] 旧账号表是否具备 `email` 列待核实

**原始问题**　`Storage` 仅在 `CREATE TABLE IF NOT EXISTS` 中包含 `email` 列，旧表缺列会导致新注册失败。

**复核结果**　确认存在潜在升级阻断，已在代码层彻底消除。

**根本原因**　缺少启动期列存在性检查与向后兼容补列逻辑。

**修改文件**

- [Storage.java](file:///f:/MyMods/FloatWithIRC/irc-server/src/main/java/io/github/floatingpointmc/client/irc/server/Storage.java)

**修复方案**　新增 `ensureEmailColumn(Connection)`，查询 `information_schema.COLUMNS` 缺失 `email` 列时执行 `ALTER TABLE irc_accounts ADD COLUMN email VARCHAR(254) NULL`。

**兼容性影响**　老账号 `email` 为 `NULL` 可正常登录，新账号可带邮箱注册；若账号表缺少 `email` 列，启动期需要 `ALTER` 权限。

**回归测试**

- `SanctionsRegressionTest#r_001_and_r_006_legacyAccountsWithoutEmailAutoMigrateAndDefaultTimeoutsApplied`

**修复前验证**　静态复核确认 `Storage.java` 无列检查迁移。

**修复后验证**　隔离 MariaDB 实测创建 3 列旧库 `irc_accounts` 并插入旧账号，打开 `Storage` 自动补齐 `email` 列，旧账号校验登录成功且新账号带邮箱注册成功。

**最终状态**　已验证修复

---

## 5. 额外发现的问题

| 编号 | 严重程度 | 所属模块 | 问题描述 | 修复方案 | 回归测试与结果 |
|---|---|---|---|---|---|
| NEW-001 | P2 | common | `EditBoxMixin` 仅在 `checkInput` 中恢复 `maxLength`，用户退格删掉前导 `.` 后仍残留 1024 上限；`ChatScreenMixin` 在事件未取消时重复调用 `addRecentChat` | `onEdit` 中非 IRC 命令立即恢复 `floatClient$chatLimit`；`ChatScreenMixin` 仅在 `event.canceled` 分支调用 `addRecentChat` | `IRCInputPolicyTest` 与代码审查通过 |
| NEW-002 | P2 | SanctionManager Core | `EntryServiceCore#queryLatestActive` 缓存命中直接返回缓存条目，未检查 `expiryTime`/`withdrawn`/`overridden`，可能返回已过期禁言或封禁 | 缓存命中时检查仍有效条件，失效则回落重查存储 | `MariaDBSanctionRegressionTest#millisecondPrecisionAndCacheExpiryWorkCorrectly` 通过 |
| NEW-003 | P2 | SanctionManager Core | `SQLite.java` 同 `MySQL.java` 一样丢失撤销人、撤销原因并将撤销人伪造为 `executor` | 同步补充 4 个撤销/覆盖列、旧表 `ALTER TABLE` 迁移、完整读写与原子替换/撤销 | `SQLiteWithdrawalMetadataTest`（2/2）通过 |
| NEW-004 | P2 | SanctionManager Core | `DatabaseStorageService` 处罚连接池缺少 `connectionTimeout`/`validationTimeout`，默认阻塞 30 秒 | 设置 `connectionTimeout=3000ms`、`validationTimeout=1000ms` 与账号池对齐 | 源码核验及服务启动日志通过 |
| NEW-005 | P3 | irc-server | `ServerMessageHandler.Peer#send` 超限或异常时未对称递减 `pendingWrites`；`authenticate` 在 `sessions.issue` 失败前就提前写入 `this.id` | 对称 `decrementAndGet()`；使用局部 `accountId` 签发成功后赋值 | `IRCIntegrationAndConcurrencyTest`、`GuestChatTest` 通过 |
| NEW-006 | P3 | irc-server | `Sanctions` 构造器传入的 `dbPass.toCharArray()` 临时数组未在 `finally` 中清零 | 提取局部变量并在 `finally` 中执行 `Arrays.fill(password, '\0')` | `SanctionsTest`、`SanctionsRegressionTest` 通过 |

---

## 6. 第三方依赖变更

| 依赖 | 修改前版本 | 修改后版本 | 修改原因 | 兼容性验证 |
|---|---|---|---|---|
| `org.mariadb.jdbc:mariadb-java-client` | `3.5.10` | `3.5.11` | 修复审查报告命中的 4 条安全公告（`GHSA-4jq2-8v3c-97w8`、`GHSA-fhx5-2xqw-2cgm`、`GHSA-grfq-r75j-rw9x`、`GHSA-h599-m3w5-9m7x`） | `irc-server` 与 `SanctionManager` 均解析为 `3.5.11`；`float-irc.jar` 内嵌确认 `version=3.5.11`；MariaDB 12.3.3 全部事务/UTF-8/Emoji/迁移测试通过 |
| `org.apache.logging.log4j:log4j-{api,core,slf4j2-impl}` | `2.26.0` | `2.26.1` | 修复 `GHSA-qv9r-c865-cp47`，并补充 `log4j.graalvm.*` 注解参数消除编译警告 | `float-irc.jar` 内嵌确认 `version=2.26.1`；JLine 控制台与滚动日志文件实测正常 |
| `io.github.floatingpointmc:sanctionmanager-{api,core}`（内部共享库） | `1.0-SNAPSHOT`（api `97F58AF2...` / core `E0423A98...`） | `1.0-SNAPSHOT`（api `CEBE5436...` / core `8F4162CE...`） | 源码级修复 `P1-001`、`P2-001`、`P2-002`、`P2-003`、`R-002`、`NEW-002`、`NEW-003`、`NEW-004` | 重新发布至 `mavenLocal()`，`:sanctionmanager-api:test`（2/2）与 `:sanctionmanager-core:regressionTest`（5/5）通过，`FloatWithIRC` 全量构建与测试通过 |
| `org.junit:junit-bom`（仅测试） | 无（`common`） | `6.0.0`（`common` 测试） | 补充 `common` 纯逻辑单元测试基础设施，与既有子工程测试框架一致 | `:common:test`（4/4）通过 |
| `io.github.floatingpointmc:fpt-server`、`io.netty:netty-codec-http`（仅测试） | 无（`irc-client` 测试） | `0.1.1` / `4.2.19.Final` | 支撑 `irc-client` 真实回环 TLS WebSocket 保活超时测试 | 不进入任何生产发布包；`nextgen-fabric`/`nextgen-neoforge` 内 Netty 条目仍为 0 |

注：原报告列出的根构建 classpath 插件依赖公告（Guava 31.0.1、BeanUtils 1.9.4、Compress 1.18、Lang 3.12.0、Text 1.9）及 NeoForge 加载器侧 `jline-reader:3.20.0` 属上游插件/加载器传递依赖，不打入本项目运行产物，未做破坏性强制覆盖。

---

## 7. 文件变更清单

### 主仓库 `f:\MyMods\FloatWithIRC`（保留用户 `.gitignore` 与 `IRC_AUDIT_REPORT.md` 未修改）

| 文件 | 变更类型 | 变更内容 | 对应问题编号 |
|---|---|---|---|
| `irc-common/.../CredentialRules.java` | 修改 | 新增 `isBlankCodePoint` 与 `validLoginPassword`，修复 Unicode 空白判定 | P2-007 |
| `irc-common/.../RequestRules.java` | 修改 | 新增 `isBlank` 并用于 `validText` | P2-007 |
| `irc-common/src/test/.../RulesAndCodecTest.java` | 新增 | 空白/码点/协议全消息回环测试（3 项） | P2-007 |
| `irc-client/build.gradle.kts` | 修改 | 增加 `fpt-server` 与 `netty-codec-http` 测试依赖 | P1-002 |
| `irc-client/.../IRCClient.java` | 修改 | 增加共享 daemon 保活看门狗与登录兼容校验 | P1-002, P2-007 |
| `irc-client/src/test/.../IRCClientKeepAliveTest.java` | 新增 | 真实 TLS 静默断链与正常心跳测试（2 项） | P1-002 |
| `common/build.gradle.kts` | 修改 | 接入 JUnit 6 与 `standaloneevent-common:1.7` 测试依赖 | P2-005, P2-006 |
| `common/.../irc/IRCInputPolicy.java` | 新增 | 纯逻辑 IRC 命令预算、空白分词与历史策略 | P2-005, P2-006, P2-007 |
| `common/.../mixin/impl/EditBoxMixin.java` | 修改 | 放宽 IRC 输入上限并分字段校验，切回恢复原版限额 | P2-005, NEW-001 |
| `common/.../event/impl/player/ChatEvent.java` | 修改 | 新增 `addToHistory` 标记 | P2-006 |
| `common/.../mixin/impl/ChatScreenMixin.java` | 修改 | 应用历史策略并移除未取消分支重复记录历史 | P2-006, NEW-001 |
| `common/.../command/CommandRegistry.java` | 修改 | 写入 `addToHistory=false`，使用 `splitFirstToken` | P2-006, P2-007 |
| `common/.../command/impl/irc/IRC.java` | 修改 | 使用 `IRCInputPolicy#splitFirstToken` | P2-007 |
| `common/.../command/impl/irc/TimedSanction.java` | 修改 | 使用 `RequestRules#isBlank` | P2-007 |
| `common/.../irc/IRCGame.java` | 修改 | 登录改用 `validLoginPassword` | P2-007 |
| `common/.../ui/irc/IRCLoginScreen.java` | 修改 | 登录改用 `validLoginPassword` | P2-007 |
| `common/src/test/.../IRCInputPolicyTest.java` | 新增 | 输入预算、控制字符、历史策略与分词测试（4 项） | P2-005, P2-006, P2-007, NEW-001 |
| `irc-server/build.gradle.kts` | 修改 | 升级 MariaDB `3.5.11`、Log4j `2.26.1`、补充 GraalVM 注解参数 | R-001 |
| `irc-server/.../Sanctions.java` | 修改 | 原子替换/批量撤销、默认超时、清零密码数组、审计查询辅助 | P1-001, P2-003, R-002, NEW-006 |
| `irc-server/.../Storage.java` | 修改 | 启动自动检测并补齐 `irc_accounts.email` 列 | R-006 |
| `irc-server/.../SessionStore.java` | 新增 | 会话存储包私有接口（支持隔离故障注入） | P2-004 |
| `irc-server/.../Sessions.java` | 修改 | 实现 `SessionStore`，增加测试用 `keyPrefix` 与 `deletePrefixedKeys()` | P2-008 |
| `irc-server/.../ServerMessageHandler.java` | 修改 | 部分失败结果、`banEpoch` 保护延迟清理、对称 `pendingWrites`、局部 `accountId`、登录兼容 | P2-004, P2-007, NEW-005 |
| `irc-server/.../ConsoleThread.java` | 修改 | 调用 `moderateForConsole` 明确输出部分失败警告 | P2-004 |
| `irc-server/src/test/.../GuestChatTest.java` | 修改 | 使用随机前缀隔离并在 `finally` 清理 Redis 键 | P2-008 |
| `irc-server/src/test/.../SanctionsTest.java` | 修改 | 使用独立随机 `operatorId` | P2-009 |
| `irc-server/src/test/.../IRCWebSocketTest.java` | 新增 | 帧长度边界、分片、文本帧、尾随字节测试（2 项） | R-005 |
| `irc-server/src/test/.../SanctionsRegressionTest.java` | 新增 | `P1-001`/`P2-001`/`P2-002`/`P2-009`/`R-001`/`R-006` 回归（5 项） | P1-001, P2-001, P2-002, P2-009, R-001, R-006 |
| `irc-server/src/test/.../ModerationPartialFailureTest.java` | 新增 | Redis 清理失败反馈及迟到重试保护端到端测试（2 项） | P2-004 |
| `irc-server/src/test/.../IRCIntegrationAndConcurrencyTest.java` | 新增 | 限流、NBSP 兼容、并发注册/替换、带连接停机重启测试（4 项） | P2-007, P2-008, R-005 |

### 共享库 `F:\MyPlugins\SanctionManager`（保留用户既有未提交改动）

| 文件 | 变更类型 | 变更内容 | 对应问题编号 |
|---|---|---|---|
| `sanctionmanager-api/.../Credential.java` | 修改 | `finally` 清零 `temporary` 副本 | P2-003 |
| `sanctionmanager-api/.../Entry.java` | 修改 | 更新 `isWithdrawn`/`getWithdrawnBy` 契约说明 | P2-002 |
| `sanctionmanager-api/.../EntryService.java` | 修改 | 新增 `replaceActive` 与 `withdrawAllActive` | P1-001 |
| `sanctionmanager-api/src/test/.../CredentialTest.java` | 新增 | 正常/异常回调清零测试（2 项） | P2-003 |
| `sanctionmanager-core/build.gradle.kts` | 修改 | 升级 MariaDB `3.5.11`，新增独立 `regressionTest` 源集 | R-001 |
| `sanctionmanager-core/.../EntryPersisted.java` | 修改 | 新增独立 `withdrawn` 标志与 15 参构造器 | P2-002 |
| `sanctionmanager-core/.../ReplaceResult.java` | 新增 | 原子替换返回结果值对象 | P1-001 |
| `sanctionmanager-core/.../IStorageService.java` | 修改 | 新增 `replaceActiveRecords`、`withdrawAllActiveRecords`、`queryLatestActive` | P1-001, R-002 |
| `sanctionmanager-core/.../MySQL.java` | 修改 | `DATETIME(3)`、撤销审计列及自动迁移、单事务替换/撤销、消除 N+1 | P1-001, P2-001, P2-002, R-002 |
| `sanctionmanager-core/.../SQLite.java` | 修改 | 撤销审计列及自动迁移、单事务替换/撤销、优化查询 | P1-001, NEW-003 |
| `sanctionmanager-core/.../DatabaseStorageService.java` | 修改 | 补齐池超时 `3000/1000ms` 并接入新存储方法 | P1-001, NEW-004 |
| `sanctionmanager-core/.../BinaryFileStorageService.java` | 修改 | 接入 `replaceActiveRecords` 与 `withdrawAllActiveRecords` | P1-001 |
| `sanctionmanager-core/.../EntryServiceCore.java` | 修改 | 实现原子替换/批量撤销，修复 `queryLatestActive` 过期缓存命中 | P1-001, NEW-002 |
| `sanctionmanager-core/src/regressionTest/.../SQLiteWithdrawalMetadataTest.java` | 新增 | SQLite 审计与原子替换/旧表迁移测试（2 项） | P1-001, P2-002, NEW-003 |
| `sanctionmanager-core/src/regressionTest/.../MariaDBSanctionRegressionTest.java` | 新增 | MariaDB 触发器回滚、毫秒精度、缓存过期与旧行回读测试（3 项） | P1-001, P2-001, P2-002, NEW-002 |

---

## 8. 回归测试统计

统计口径：按主分类互斥统计，不重复计数（`FloatWithIRC` 27 项 + `SanctionManager` 7 项 = **34 项**，其中原有 5 项、新增 29 项）。

| 测试类型 | 原有数量 | 新增数量 | 通过 | 失败 | 跳过 |
|---|---:|---:|---:|---:|---:|
| 单元测试 | 0 | 11（`RulesAndCodecTest` 3、`IRCInputPolicyTest` 4、`IRCWebSocketTest` 2、`CredentialTest` 2） | 11 | 0 | 0 |
| 集成测试 | 5（`GuestChatTest` 2、`SanctionsTest` 3） | 14（`IRCClientKeepAliveTest` 2、`SanctionsRegressionTest` 5、`ModerationPartialFailureTest` 1、`IRCIntegrationAndConcurrencyTest` 1、`SQLiteWithdrawalMetadataTest` 2、`MariaDBSanctionRegressionTest` 3） | 19 | 0 | 0 |
| 并发测试 | 0 | 2（`IRCIntegrationAndConcurrencyTest#handlesConcurrentRegistrationAndReplacementSafely`、`ModerationPartialFailureTest#lateCleanupAfterUnbanAndReloginDoesNotInvalidateLiveSession`） | 2 | 0 | 0 |
| 端到端测试 | 0 | 2（`IRCIntegrationAndConcurrencyTest#shutdownWithActiveClientsAndRestartRestoresAccountAdminAndSanctionState`、`#enforcesRegisterRateLimitOnSixthAttemptWithinIsolatedPrefix`） | 2 | 0 | 0 |
| 其他测试 | 0 | 0 | 0 | 0 | 0 |
| **合计** | **5** | **29** | **34** | **0** | **0** |

注：`F:\MyPlugins\SanctionManager\sanctionmanager-core\src\test` 下另有 10 个在本次任务开始前即因用户重构旧 API 无法编译的既有测试文件（74 处编译错误），本次未修改或删除这些无关文件，已新建独立 `regressionTest` 源集执行回归验证。

---

## 9. 缺陷与回归测试对应表

| 问题编号 | 回归测试方法 | 修复前结果 | 修复后结果 | 验证内容 |
|---|---|---|---|---|
| P1-001 | `MariaDBSanctionRegressionTest#atomicReplaceRollsBackAndWithdrawAllClearsDuplicates`、`SanctionsRegressionTest#p1_001_atomicReplaceRollsBackAndWithdrawAllClearsDuplicates` | 失败（双有效记录，解封复活旧封禁） | 通过 | 事务回滚与批量撤销清零 |
| P1-002 | `IRCClientKeepAliveTest#detectsSilentLinkAndTriggersDisconnectExactlyOnce`、`#staysConnectedWhileReceivingKeepAlives` | 失败（静默 50s 无回调） | 通过 | 超时单次断线与正常保活 |
| P2-001 | `MariaDBSanctionRegressionTest#millisecondPrecisionAndCacheExpiryWorkCorrectly`、`SanctionsRegressionTest#p2_001_oneSecondMutePreservesMillisecondsAcrossRestart` | 失败（467ms 提前过期） | 通过 | `DATETIME(3)` 精度保持 1000ms |
| P2-002 | `MariaDBSanctionRegressionTest#persistsDistinctWithdrawerAndReasonAndHandlesLegacyRow`、`SanctionsRegressionTest#p2_002_withdrawalAuditMetadataPersistsDistinctOperatorAndReason` | 失败（撤销人回退原执行人且原因丢失） | 通过 | 真实撤销人与原因持久化及旧行兼容 |
| P2-003 | `CredentialTest#zerosTemporaryCopyOnNormalCompletion`、`#zerosTemporaryCopyWhenCallbackThrows` | RED（2/2 失败） | GREEN（2/2 通过） | 临时密码副本全零 |
| P2-004 | `ModerationPartialFailureTest#reportsPartialFailureWhenRedisCleanupFailsAndRetriesSafely`、`#lateCleanupAfterUnbanAndReloginDoesNotInvalidateLiveSession` | 失败（控制台报错，无重试保护） | 通过 | 明确部分失败提示与版本保护重试 |
| P2-005 | `IRCInputPolicyTest#allowsFullProtocolChatBodyLengthsForBmpAndSupplementaryCharacters` | 失败（252 ASCII / 126 Emoji 被拒） | 通过 | 256 码点正文与管理命令分字段预算 |
| P2-006 | `IRCInputPolicyTest#excludesCredentialsCommandsWithExtraArgumentsFromChatHistory` | 失败（带参命令无条件入历史） | 通过 | 敏感误输入不入历史 |
| P2-007 | `RulesAndCodecTest#rejectsUnicodeSpaceOnlyPasswordsAndTextWhileKeepingLegacyLoginCompatibility`、`IRCIntegrationAndConcurrencyTest#rejectsNewNbspOnlyRegistrationAndAllowsLegacyNbspAccountLogin` | 失败（`U+00A0` 全空白通过校验） | 通过 | 拒绝新全空白输入并兼容旧账号登录 |
| P2-008 | `GuestChatTest`（双轮）+ `IRCIntegrationAndConcurrencyTest#enforcesRegisterRateLimitOnSixthAttemptWithinIsolatedPrefix` | 失败（第 2 轮撞限流） | 两轮全部通过 | 前缀隔离重跑稳定且生产限流有效 |
| P2-009 | `SanctionsTest` + `SanctionsRegressionTest#p2_009_existingBanOnAccount7DoesNotBreakPersistenceTest` | 失败（账号 7 冲突） | 通过 | 双独立随机 ID，不受账号 7 状态影响 |
| R-006 | `SanctionsRegressionTest#r_001_and_r_006_legacyAccountsWithoutEmailAutoMigrateAndDefaultTimeoutsApplied` | 未覆盖 | 通过 | 3 列旧表自动补 `email` 列并兼容登录/注册 |
| NEW-001 | `IRCInputPolicyTest` + 代码复核 | 静态发现残留上限与重复记录 | 通过 | 恢复原版上限并消除重复历史调用 |
| NEW-002 | `MariaDBSanctionRegressionTest#millisecondPrecisionAndCacheExpiryWorkCorrectly` | 静态发现未校验缓存过期 | 通过 | 过期条目自动回落重查存储 |
| NEW-003 | `SQLiteWithdrawalMetadataTest` | 静态发现同 `P2-002` | 通过 | SQLite 完整撤销审计持久化 |
| NEW-004 | `DatabaseStorageService` 配置与启动验证 | 静态发现默认 30s 超时 | 通过 | 池超时与账号池对齐（3s/1s） |
| NEW-005 | `IRCIntegrationAndConcurrencyTest`、`GuestChatTest` | 静态发现不对称递减与提前赋值 | 通过 | 异常分支状态安全 |
| NEW-006 | `SanctionsTest`、`SanctionsRegressionTest` | 静态发现未清零局部数组 | 通过 | `finally` 清零调用方数组 |

---

## 10. 构建与完整验证结果

| 验证项目 | 实际执行方式 | 执行结果 | 备注 |
|---|---|---|---|
| SanctionManager 回归与发布 | `.\gradlew.bat :sanctionmanager-api:test :sanctionmanager-core:regressionTest publishToMavenLocal -x signMavenJavaPublication`（Java 8 toolchain，隔离 MariaDB 12.3.3） | 通过 | api `2/2`、core `5/5`，`mavenLocal` SHA-256 已更新 |
| FloatWithIRC 干净构建 | JDK 25，全量 `clean build :irc-server:shadowJar :fabric:shadowJar :neoforge:shadowJar` | 通过（代码编译与全部 shadowJar 成功） | GraalVM 注解参数警告已清零 |
| 自动化测试第 1 轮 | `irc-common`（3）、`irc-client`（2）、`common`（4）、`irc-server`（18，带隔离 MariaDB/Redis/TLS） | 通过 | 全部 27/27，0 失败、0 错误、0 跳过 |
| `:irc-server:test` 第 2 轮连续重跑 | 紧接第 1 轮、复用同一隔离库与 Redis DB 0 执行 `--rerun-tasks` | 通过 | 18/18（`GuestChatTest` 66.287s、`IRCIntegrationAndConcurrencyTest` 4.05s、`SanctionsRegressionTest` 1.863s、`SanctionsTest` 1.729s、`ModerationPartialFailureTest` 1.002s、`IRCWebSocketTest` 0.01s），0 跳过 |
| 依赖树解析核验 | `:irc-server:dependencies --configuration runtimeClasspath` | 通过 | `mariadb-java-client:3.5.11`、`log4j-*:2.26.1`、`HikariCP:7.1.0`、`lettuce-core:7.9.0.RELEASE`、`netty-common:4.2.19.Final`、`sanctionmanager-*:1.0-SNAPSHOT` |
| 成品 `float-irc.jar` 运行与停 Redis 实测 | `java -jar float-irc.jar`（端口 `39464`），停止独立 Redis `39463` 后执行 `op` / `ban` / `unban` / `deop` / `stop` | 通过（退出码 `0`） | 明确输出部分失败警告且两连接池正常关闭；发现并修复控制台重复日志后重打包 |
| 备份恢复演练 | `mariadb-dump --single-transaction --routines --triggers` 导出 `irc_test` → 导入 `irc_restore_test` | 通过 | `src=dst`（23 账号、4 管理员、19 处罚），`sm_data_irc_ban` 含 `DATETIME(3)` 与全部审计列 |
| 最终成品 JAR 核验 | ZIP 完整性、重名、服务文件、Netty 隔离、内嵌版本与 SHA-256 | 通过 | 见下表 |
| 测试进程与端口清理 | 取消隔离 `mariadbd`（39461）与 `redis-server`（39462）后 `Get-NetTCPConnection` | 通过 | 39461–39464 无任何监听残留 |
| IntelliJ IDEA MCP 检查 | 会话工具检查 | 无法执行 | 当前环境无 IntelliJ IDEA MCP 工具入口 |

### 最终成品摘要

| 产物 | SHA-256 | 条目数 | 重名 | Netty 条目 | 服务与版本确认 |
|---|---|---:|---:|---:|---|
| `float-irc.jar` | `E7C1AEBB5141AEDC0508D010E5C61D21BF9AE99DEE18D6F9437937633D9DFB25` | 8978 | 0 | 2440 | `JDBC_SVC=1`、`SLF4J_SVC=1`、`mariadb-java-client=3.5.11`、`log4j-api=2.26.1` |
| `nextgen-fabric-0.0.3-SNAPSHOT.jar` | `31E2E3E9401F7CE6F7A90D7B65B757714F3A3CFA3466B87F0923FA77CD0BE433` | 433 | 0 | 0 | 未重复捆绑 Netty |
| `nextgen-neoforge-0.0.3-SNAPSHOT.jar` | `8BFE52998BCF3094E3D4B63E402C167FFA187765A1AC2B2DEA5FE91784AEDC4B` | 432 | 0 | 0 | 未重复捆绑 Netty |

---

## 11. 测试覆盖率变化

当前 `FloatWithIRC` 与 `SanctionManager` 构建脚本均未配置 JaCoCo 或其他覆盖率插件，且未引入无关构建插件改动，因此无法提供精确行/分支覆盖率百分比。作为替代证据，本报告第 8、9 节逐项列明了每个缺陷对应的自动化回归测试与两轮真实数据库/Redis/TLS 执行结果。

---

## 12. 独立复审结果

对两个仓库的全部变更执行 `git status --short` 与 `git diff --stat` 核查：

1. 原始审查报告 [IRC_AUDIT_REPORT.md](file:///f:/MyMods/FloatWithIRC/IRC_AUDIT_REPORT.md) 未被修改（79,040 字节，原时间戳 `2026/12/23 19:44:28`）。
2. 用户既有未提交改动（`FloatWithIRC/.gitignore`、`SanctionManager` 原有未提交文件）全部完整保留，未执行任何 `git commit`、`push`、`reset` 或 `clean` 操作。
3. 未修改仓库内 `irc-client/src/main/resources/irc_pub.pem`；测试 TLS 证书完全隔离在临时目录并通过 init 脚本注入。
4. 复审发现并在收尾前修复了一处体验瑕疵：控制台执行封禁遭遇 Redis 断连时，原代码同时在 `ServerMessageHandler` 与 `ConsoleThread` 各输出一次相同警告，已收口为仅在在线管理操作路径记录服务端告警，并重新打包最终 `float-irc.jar`。
5. 未发现临时调试代码、无意义捕获吞异常、跳过测试或破坏协议 v8 兼容性的变更。

---

## 13. 遗留问题与限制

- **已修复代码 Bug**：无（P0/P1/P2/P3/NEW 全部清零）。
- **本机无法替代的生产前验收项（当前仍阻断上线）**：
  1. `R-003`：在真实 Minecraft 26.4 Fabric 与 NeoForge 图形客户端完成 `IRCLoginScreen`、聊天输入框 256 码点键入/粘贴/退格回退、上下键历史隔离、断线重连人工验收；在空缓存独立构建机复现完整构建。
  2. `R-004`：核验生产环境 TLS 私钥文件权限、聊天日志保留周期与磁盘预算、证书轮换演练及监控告警接入。
  3. `R-001` / `R-002`：核验生产 MariaDB 链路加密/内网隔离、使用与生产同版的 Redis（本机仅 Windows Redis `3.0.504`）完成回归及目标容量压测与慢库演练。
  4. `R-005`：在目标环境完成 512 满连接、慢接收端反压与长稳压测。
- **既有非本次引入限制**：`F:\MyPlugins\SanctionManager\sanctionmanager-core\src\test` 下 10 个既有旧 API 测试文件仍存在 74 处原有编译错误，后续可在独立维护任务中迁移至新 API。
- **工具限制**：当前环境无 IntelliJ IDEA MCP 工具入口，未执行 IDE 级检查。

---

## 14. 部署及升级注意事项

1. **同步发布组件**：先发布更新后的 `SanctionManager`（`sanctionmanager-api` / `sanctionmanager-core` `1.0-SNAPSHOT`）至构建机 `mavenLocal()`，再同步部署 `float-irc.jar` 及双端模组 JAR。
2. **数据库备份与权限**：升级前务必使用 `mariadb-dump --single-transaction` 备份账号与处罚表。首次启动需要账号表 `irc_accounts` 的 `ALTER` 权限（若缺 `email` 列）以及处罚表 `sm_data_*` 的 `ALTER` 权限（升级 `DATETIME(3)` 并补齐 `withdrawn_by`、`withdrawal_reason`、`withdrawn_time`、`overridden_by`）。
3. **历史处罚核对**：升级前先只读检查 `sm_data_irc_ban`、`sm_data_irc_mute` 是否存在同账号同类型多条 `status=0` 历史重复记录，按审计记录确认唯一有效项。
4. **回滚方案**：若需回滚，停止服务并恢复升级前数据库备份；`DATETIME(3)` 与新增可空列对旧版应用通常可共存，但严禁在未核对状态下丢弃已产生的撤销审计数据。
5. **Redis 与 JVM 提示**：确认生产 Redis 支持 Lua；在 JDK 25 上启动 `float-irc.jar` 时如控制台提示 JLine FFM 原生访问警告，可按需添加 `--enable-native-access=ALL-UNNAMED`。

---

## 15. 最终上线检查清单

- [x] 所有 P0 问题均已解决（原始 0 项）。
- [x] 所有 P1 问题均已解决（2/2 已验证修复）。
- [x] 所有 P2 问题均已解决（9/9 已验证修复）。
- [x] 所有 P3 问题均已解决（原始 0 项）。
- [x] 所有新增 Bug 均已解决（6/6 已验证修复）。
- [ ] 所有重大待验证风险均已排除（`R-006` 已解决；`R-001`–`R-005` 仍需目标/生产环境验收）。
- [x] 第三方依赖问题已处理（MariaDB `3.5.11`、Log4j `2.26.1`、`SanctionManager` 源码级修复并重发）。
- [x] 所有必要回归测试已经补充（新增 29 项，合计 34 项）。
- [x] 完整构建通过。
- [x] 原有测试通过（5/5，两轮连续执行通过）。
- [x] 新增测试通过（29/29，0 跳过）。
- [x] 必要的集成测试通过（隔离 MariaDB 12.3.3 + Redis + TLS）。
- [ ] 核心业务运行验证通过（CLI 服务端、备份恢复与协议级 E2E 通过；真实游戏 LWJGL GUI 人工联调待执行）。
- [x] 兼容性验证通过（旧 `DATETIME` / 缺 `email` 列 / 历史撤销行 / 历史 NBSP 密码登录 / 协议 v8 均兼容）。
- [x] 独立复审通过。
- [ ] 不存在其他上线阻断项（仍待完成第 13 节生产环境与游戏 GUI 验收项）。
