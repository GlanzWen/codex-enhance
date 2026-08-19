# CX 1.4.0 - Codex 任务、快照与验证运行时

CX V1.4 是一个本地命令行工具骨架，用来验证任务状态、代码修改、任务范围、编译和测试门禁、checkpoint 查看、安全 patch 恢复、恢复事务管理、验证报告、任务级 Context/Decision、可筛选事件历史导出和只读完整性校验的最小闭环：

`Task State -> Git Diff -> Scope Guard -> Compile/Test Gate -> Checkpoint -> Context / Decision -> Resume Prompt -> Safe Restore -> Restore History -> Rollback -> Verification Report`

它不是 Codex 的替代品，也不是完整 Agent 平台。当前实现负责把任务状态、Git 修改状态、任务范围、checkpoint、任务级 Context、Decision、事件历史和验证报告落盘，生成可交给 Codex 继续执行的恢复 Prompt，并支持可配置的编译/测试命令、指定 checkpoint 的 patch dry-run 预检、显式应用和受保护回滚。

## 当前实现

- Maven 多模块工程：
  - `cx-common`
  - `cx-core`
  - `cx-adapter-git`
  - `cx-adapter-codex`
  - `cx-cli`
- 文件型任务状态：`.cx/tasks/<taskId>/task.yaml`
- 文件型 checkpoint：`.cx/tasks/<taskId>/checkpoints/<checkpointId>.yaml`
- 文件型任务补充上下文：`.cx/tasks/<taskId>/context/CTX-xxx.yaml`
- 文件型任务已确认决策：`.cx/tasks/<taskId>/decisions/DEC-xxx.yaml`
- 任务事件历史：`.cx/tasks/<taskId>/history/events.jsonl`，采用追加写入的 JSONL 格式。
- `context add`、`context list`、`context build` 维护当前任务的补充上下文；类型限定为 `CONSTRAINT`、`ARCHITECTURE`、`CODE`、`ERROR`、`TEST`、`HISTORY`，优先级范围为 `0` 到 `9`，数值越小越重要。
- `decision add`、`decision list` 维护当前任务的已确认决策；本版产生的决策状态固定为 `ACTIVE`。
- `context build --max-chars N` 与 `resume` 都按确定性字符预算选择 Context 和 Decision：依次按优先级、时间戳、ID 排序；下一个完整块会超出预算时立即停止，不截断内容，也不会继续尝试后续条目。
- `resume` 会在“当前状态”与“Git 状态”之间插入预算内的“已确认决策”“任务补充上下文”和“补充上下文预算”章节。
- `history` 查看当前任务的事件历史，默认显示最近 50 条，可用 `--limit 1..1000` 控制数量；列表从事件日志末尾截取，不修改日志文件。
- `history` 支持 `--type`（可重复）、`--reference`、`--since`、`--until` 过滤；时间戳单位为 epoch 毫秒，边界包含在内，过滤后再从尾部截取 `limit` 条。
- `history --json` 输出 JSON 数组，字段与事件 JSONL 保持一致，适合脚本读取；不会因为 JSON 输出而增加敏感内容。
- `history --json --output <文件路径>` 在标准输出 JSON 的同时写入同一内容。相对路径以当前工作区解析，父目录会自动创建，普通目标文件可覆盖；`--output` 不能脱离 `--json` 使用，且拒绝覆盖当前任务的 `events.jsonl` 或其已存在的符号链接别名。无匹配事件时会写出 `[]`，导出不会修改源 JSONL。
- `history --check` 只读校验当前任务的事件 JSONL：跳过空行，校验 JSON 格式、连续的 `EVT-xxx` 编号、任务 ID、事件类型和正时间戳。成功时输出有效事件数；失败时只输出首个问题的物理行号和结构性原因，不回显原始日志行。`--check` 不能与查询、JSON 或导出参数组合使用。
- 任务创建、Context/Decision 写入、Context 构建、checkpoint、resume、verify、restore 应用和 rollback 会记录事件。事件摘要只保存动作元数据和引用 ID，不保存 Context/Decision 原文、命令参数或验证诊断。
- Git 基础读取：
  - 当前分支
  - 当前提交
  - 修改文件列表
  - diff 文本，失败时降级为修改清单
- Git 修改展示默认忽略 `.cx/` 运行时目录，避免 CX 自身状态文件干扰业务 diff。
- checkpoint 会额外保存：
  - `<checkpointId>-changes.txt`
  - `<checkpointId>-diff.patch`
- `resume` 会对比 checkpoint 记录的 Git 状态与当前 Git 状态，并在 Prompt 中给出一致或不一致提示。
- `resume --checkpoint CP-xxx` 可以指定 checkpoint 生成恢复 Prompt。
- `checkpoint list` 可以列出当前任务下的所有 checkpoint。
- `checkpoint show CP-xxx` 可以查看 checkpoint 元信息、修改清单和 patch。
- `checkpoint diff CP-A CP-B` 可以对比两个 checkpoint 的 Git 元信息、仅存在于一侧的修改清单，以及 patch 内容是否相同。
- `restore --checkpoint CP-xxx` 默认只做 dry-run 预检，不修改当前工作区。
- `restore --checkpoint CP-xxx --apply` 会先完成 dry-run 预检；预检通过后自动创建一个“恢复前” checkpoint，并为本次 patch 实际影响的文件保存恢复事务。
- 恢复事务保存在 `.cx/tasks/<taskId>/restores/RST-xxx/`，其中记录恢复前文件副本和恢复后 SHA-256 校验值。
- `restore list` 列出当前任务的所有恢复事务、来源 checkpoint、恢复前 checkpoint、状态和受影响文件数。
- `restore show RST-xxx` 查看指定恢复事务的元信息、受影响文件和恢复后 SHA-256，不输出备份文件内容。
- `restore rollback` 默认回滚最新一笔未回滚恢复事务，也可以用 `restore rollback --restore RST-xxx` 选择指定事务。回滚前会逐文件检查恢复后的 SHA-256；发现用户在恢复后修改过文件时拒绝操作并列出文件，避免覆盖用户改动。
- `task --include <glob> --exclude <glob> "任务标题"` 将允许和禁止修改的路径规则落盘到当前任务；未提供 `--include` 时默认允许所有工作区相对路径，`--exclude` 优先于允许规则。
- `task update` 更新当前任务的状态、当前步骤和下一步动作。`--status` 使用既有任务状态枚举且大小写不敏感；状态必须符合 V1.4 有向生命周期：`CREATED -> ANALYZING -> PLANNING -> IMPLEMENTING -> TESTING -> REVIEWING -> COMPLETED`，测试或评审可回到实现，未完成状态可暂停或失败，暂停后由操作者显式选择恢复阶段，失败后只能重新分析，完成态不可离开。`--current-step` 与 `--next-action` 不能为空。非法迁移返回退出码 `2`，且不改写任务或事件日志。成功更新会刷新任务时间戳并记录不含步骤或动作原文的 `TASK_UPDATED` 事件，`status`、`checkpoint` 与 `resume` 会读取更新后的任务信息。
- `verify` 对当前任务输出环境、Git、修改范围、编译和测试五项验证；它基于 Git 实际修改文件判断是否超出范围。
- 编译和测试默认显示为 `SKIP`，不阻断结果。只有在 `.cx/config.yaml` 中显式启用并提供命令参数列表后才会执行。
- 启用的命令以工作区为运行目录通过 `ProcessBuilder` 直接执行，不经 shell 解释；非零退出、启动失败、超时或配置损坏均记录为 `FAIL`。
- 每条命令可单独设置 `timeoutSeconds`，默认 300 秒，允许范围为 1 到 3600 秒；超时后会终止该进程。
- 验证报告记录单项状态、消息、耗时、退出码、超时值和失败分类，不保存命令标准输出或标准错误内容。
- `verify --verbose` 仅在本次终端输出失败命令最后 4096 字节的受限诊断；常见 token、密码、密钥和 Bearer 值会遮蔽，诊断内容不会写入验证报告。
- 验证失败仍会保存报告，命令退出码为 `2`；没有当前任务时返回清晰错误，不生成无归属报告。
- patch 预检或实际应用失败时，会输出 checkpoint ID、patch 涉及的可能冲突文件和底层失败原因，不输出 Java 堆栈。
- CLI 运行时已内置 no-op 日志绑定，避免 JGit 的 SLF4J 警告污染用户命令输出。
- CLI 基础命令：
  - `init`
  - `task`
  - `task update`
  - `status`
  - `diff`
  - `checkpoint`
  - `context`
  - `decision`
  - `history`
  - `resume`
  - `restore`
  - `restore rollback`
  - `restore list`
  - `restore show RST-xxx`
  - `restore rollback --restore RST-xxx`
  - `verify`

## 当前不实现

- Web UI / TUI
- 数据库、Redis、MQ、云服务
- MCP、RAG、多 Agent
- 全局 Project Memory、跨任务 Context 复用和 `.cx/memory/` 项目级文件
- LLM 自动摘要、Tokenizer、语义检索，以及自动提取聊天或代码内容
- Context 或 Decision 的编辑、删除、合并、归档和自动冲突解决
- 外部 Codex、Claude、Gemini 进程调用和 Workflow 自动状态流转
- 对 Codex 内部命令的强拦截式沙箱
- 多 checkpoint 自动合并
- patch 冲突的交互式解决
- worktree 隔离恢复管理
- 恢复事务依赖分析、批量回滚和事务合并
- 回滚后的再次撤销

## 构建和测试

本机 Maven 配置实际文件名是：

`/usr/local/apache-maven-3.6.3/conf/setting.xml`

不是：

`/usr/local/apache-maven-3.6.3/conf/settings.xml`

当前验证命令：

```bash
/usr/local/apache-maven-3.6.3/bin/mvn -s /usr/local/apache-maven-3.6.3/conf/setting.xml -Dmaven.repo.local=/usr/local/apache-maven-3.6.3/repository package
```

说明：

- 当前 Maven 运行时 Java 是 JDK21，但项目编译目标是 Java 8。
- Surefire 在当前环境使用非 fork 模式，避免 JDK21 + 本地 Surefire 组合下 fork JVM 握手失败。
- 当前目录已经初始化为 Git 仓库，V0.1 baseline 已提交。

## 使用示例

在一个已有 Git 项目中：

```bash
java -cp cx-cli/target/classes com.cx.cli.Main init
java -cp cx-cli/target/classes com.cx.cli.Main task --include 'src/main/java/order/**' --exclude 'src/main/java/payment/**' "修复订单重复提交"
java -cp cx-cli/target/classes com.cx.cli.Main task update --status IMPLEMENTING --current-step "实现订单幂等" --next-action "执行并发测试"
java -cp cx-cli/target/classes com.cx.cli.Main context add --type CONSTRAINT --priority 2 --source manual "保持 JDK8 兼容"
java -cp cx-cli/target/classes com.cx.cli.Main context list
java -cp cx-cli/target/classes com.cx.cli.Main context build --max-chars 12000
java -cp cx-cli/target/classes com.cx.cli.Main decision add --topic "构建策略" --reason "离线可复现" "使用 Maven package 验证"
java -cp cx-cli/target/classes com.cx.cli.Main decision list
java -cp cx-cli/target/classes com.cx.cli.Main history --limit 50
java -cp cx-cli/target/classes com.cx.cli.Main history --type CHECKPOINT_CREATED --json --output exports/checkpoints.json
java -cp cx-cli/target/classes com.cx.cli.Main history --check
java -cp cx-cli/target/classes com.cx.cli.Main verify
java -cp cx-cli/target/classes com.cx.cli.Main diff
java -cp cx-cli/target/classes com.cx.cli.Main checkpoint
java -cp cx-cli/target/classes com.cx.cli.Main checkpoint list
java -cp cx-cli/target/classes com.cx.cli.Main checkpoint show CP-001
java -cp cx-cli/target/classes com.cx.cli.Main checkpoint diff CP-001 CP-002
java -cp cx-cli/target/classes com.cx.cli.Main resume
java -cp cx-cli/target/classes com.cx.cli.Main resume --checkpoint CP-001
java -cp cx-cli/target/classes com.cx.cli.Main restore --checkpoint CP-001
java -cp cx-cli/target/classes com.cx.cli.Main restore --checkpoint CP-001 --apply
java -cp cx-cli/target/classes com.cx.cli.Main restore list
java -cp cx-cli/target/classes com.cx.cli.Main restore show RST-001
java -cp cx-cli/target/classes com.cx.cli.Main restore rollback
java -cp cx-cli/target/classes com.cx.cli.Main restore rollback --restore RST-001
```

```bash
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar init
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar task --include 'src/main/java/order/**' --exclude 'src/main/java/payment/**' "修复订单重复提交"
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar task update --status IMPLEMENTING --current-step "实现订单幂等" --next-action "执行并发测试"
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar context add --type CONSTRAINT --priority 2 --source manual "保持 JDK8 兼容"
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar context list
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar context build --max-chars 12000
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar decision add --topic "构建策略" --reason "离线可复现" "使用 Maven package 验证"
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar decision list
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar history --limit 50
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar history --type CHECKPOINT_CREATED --reference CP-001 --json --output exports/checkpoints.json
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar history --check
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar verify
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar verify --verbose
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar diff
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar checkpoint
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar checkpoint list
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar checkpoint show CP-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar checkpoint diff CP-001 CP-002
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar resume
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar resume --checkpoint CP-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar restore --checkpoint CP-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar restore --checkpoint CP-001 --apply
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar restore list
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar restore show RST-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar restore rollback
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar restore rollback --restore RST-001
```

`cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar` 是 shaded jar，已经包含当前 CLI 所需依赖。

## 任务 Context 与 Decision

每条 Context 和 Decision 都只属于当前任务，并以明文 YAML 保存。Context 的 `--source` 默认是 `manual`；Decision 的 `--reason` 与 `--alternative` 可以重复传入。不要将密码、Token、API Key、私钥、授权头或其他敏感值写入这些文件。

`context build --max-chars` 的预算单位是 Java 字符数，不是精确 Token 数。它用于让 `resume` 输出具有可预测的长度上界，而不引入模型、Tokenizer 或远程服务。默认预算为 `12000`，命令允许的范围为 `1` 到 `100000`。

## 启用编译和测试门禁

`init` 默认生成关闭状态的验证配置。按项目实际构建命令修改 `.cx/config.yaml` 后，下一次 `verify` 会依次执行编译和测试命令：

```yaml
verification:
  compile:
    enabled: true
    timeoutSeconds: 300
    command:
      - /usr/local/apache-maven-3.6.3/bin/mvn
      - -s
      - /usr/local/apache-maven-3.6.3/conf/setting.xml
      - -Dmaven.repo.local=/usr/local/apache-maven-3.6.3/repository
      - -DskipTests
      - compile
  test:
    enabled: true
    timeoutSeconds: 300
    command:
      - /usr/local/apache-maven-3.6.3/bin/mvn
      - -s
      - /usr/local/apache-maven-3.6.3/conf/setting.xml
      - -Dmaven.repo.local=/usr/local/apache-maven-3.6.3/repository
      - test
```

`command` 必须是 YAML 列表：第一项是可执行文件，后续每一项是一个独立参数。不要写成单行 shell 命令，不支持管道、重定向、变量展开或命令替换。`timeoutSeconds` 可省略，默认 300，范围为 1 到 3600。旧格式 `compile: true`、`test: false` 可以读取，但启用后未提供参数列表会以 `FAIL` 提示“已启用但未配置命令”。

失败时可加 `--verbose` 查看本次终端中的受限诊断尾部：

```bash
java -jar cx-cli/target/cx-cli-1.4.0-SNAPSHOT.jar verify --verbose
```

诊断尾部最多保留 4096 字节，仅存在于当前进程内。CX 会尝试遮蔽 `token`、`password`、`secret`、`apiKey`、`authorization` 和 `Bearer` 形式的常见敏感值，但它不是通用秘密检测器；不要将完整命令输出或敏感命令参数提交到版本库。

`restore` 默认是 dry-run，只复制当前工作区到临时沙箱并尝试应用 patch；只有传入 `--apply` 时，才会修改当前工作区。一次成功的 `--apply` 可由 `restore rollback` 回滚，但仅当该次 patch 影响的文件仍保持恢复后的内容。

## 设计边界

Checkpoint 保存的是 Agent 工作状态，不等同于 Git commit。它记录任务状态、当前步骤、下一步动作和 Git 状态，用于恢复上下文；它不负责还原代码文件本身。

V1.4 的事件历史仍是本地任务级 JSONL 追加日志，不是数据库审计系统：不提供并发写入协调、事件重放、事件修订或远程同步。`history --check` 只做当前文件的结构完整性检查，不提供签名、哈希链、不可篡改证明、自动修复、截断或跨任务审计。查询过滤、JSON 导出和完整性校验均不会修改事件文件；导出只支持 JSON 数组，不提供 CSV、增量导出、跨任务聚合或远程同步。V0.8 的 Context 与 Decision 是任务级、手工录入、明文持久化和确定性构建能力，不是全局 Memory、自动摘要或语义检索。V0.7 增加的可配置超时、失败分类和受限诊断仍不是强制沙箱：它基于命令执行时 Git 可见的工作区修改进行检查，不能阻止外部工具绕过 CLI 直接写入文件；配置的命令具有当前用户在该工作区内的同等权限，执行前应由项目维护者审查。当前不做 Workflow、外部 Agent 执行、多 checkpoint 自动合并、冲突交互解决、事务依赖分析、批量回滚或回滚后的再次撤销。
