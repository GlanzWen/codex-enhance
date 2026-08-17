# CX 0.4.0 - Codex 任务与快照运行时

CX V0.4 是一个本地命令行工具骨架，用来验证任务状态、代码修改、checkpoint 查看、安全 patch 恢复与恢复事务管理的最小闭环：

`Task State -> Git Diff -> Checkpoint -> Resume Prompt -> Safe Restore -> Restore History -> Rollback`

它不是 Codex 的替代品，也不是完整 Agent 平台。当前实现负责把任务状态、Git 修改状态和 checkpoint 落盘，生成可交给 Codex 继续执行的恢复 Prompt，并支持对指定 checkpoint 的 patch 做 dry-run 预检、显式应用和受保护回滚。

## 当前实现

- Maven 多模块工程：
  - `cx-common`
  - `cx-core`
  - `cx-adapter-git`
  - `cx-adapter-codex`
  - `cx-cli`
- 文件型任务状态：`.cx/tasks/<taskId>/task.yaml`
- 文件型 checkpoint：`.cx/tasks/<taskId>/checkpoints/<checkpointId>.yaml`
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
- patch 预检或实际应用失败时，会输出 checkpoint ID、patch 涉及的可能冲突文件和底层失败原因，不输出 Java 堆栈。
- CLI 运行时已内置 no-op 日志绑定，避免 JGit 的 SLF4J 警告污染用户命令输出。
- CLI 基础命令：
  - `init`
  - `task`
  - `status`
  - `diff`
  - `checkpoint`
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
- LLM 自动摘要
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
java -cp cx-cli/target/classes com.cx.cli.Main task "修复订单重复提交"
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
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar init
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar task "修复订单重复提交"
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar diff
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar checkpoint
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar checkpoint list
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar checkpoint show CP-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar checkpoint diff CP-001 CP-002
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar resume
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar resume --checkpoint CP-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar restore --checkpoint CP-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar restore --checkpoint CP-001 --apply
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar restore list
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar restore show RST-001
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar restore rollback
java -jar /Users/zcy/Desktop/codex-enhance/cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar restore rollback --restore RST-001
```

`cx-cli/target/cx-cli-0.4.0-SNAPSHOT.jar` 是 shaded jar，已经包含当前 CLI 所需依赖。

`restore` 默认是 dry-run，只复制当前工作区到临时沙箱并尝试应用 patch；只有传入 `--apply` 时，才会修改当前工作区。一次成功的 `--apply` 可由 `restore rollback` 回滚，但仅当该次 patch 影响的文件仍保持恢复后的内容。

## 设计边界

Checkpoint 保存的是 Agent 工作状态，不等同于 Git commit。它记录任务状态、当前步骤、下一步动作和 Git 状态，用于恢复上下文；它不负责还原代码文件本身。

V0.4 已增加恢复事务历史和指定事务回滚入口，但它不是完整版本控制系统：patch 能否恢复由 Git apply 的结果决定；当前不做多 checkpoint 自动合并、冲突交互解决、事务依赖分析、批量回滚或回滚后的再次撤销。

## 已固定基线

- V0.1 baseline commit: `19fad4f`
- V0.1.1 harden commit: `a6b377f`
- 当前分支默认名为 `master`，由本机 `git init` 生成。
