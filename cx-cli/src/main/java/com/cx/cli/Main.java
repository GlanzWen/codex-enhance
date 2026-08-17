package com.cx.cli;

import com.cx.cli.command.CheckpointCommand;
import com.cx.cli.command.DiffCommand;
import com.cx.cli.command.InitCommand;
import com.cx.cli.command.ResumeCommand;
import com.cx.cli.command.RestoreCommand;
import com.cx.cli.command.StatusCommand;
import com.cx.cli.command.TaskCommand;
import com.cx.cli.command.VerifyCommand;
import picocli.CommandLine;

import java.nio.file.Path;
import java.nio.file.Paths;

@CommandLine.Command(
        name = "cx",
        mixinStandardHelpOptions = true,
        version = "0.4.0",
        description = "Codex Task & Checkpoint Runtime V0.4"
)
public class Main implements Runnable {
    private final Path workspace;

    public Main() {
        this(Paths.get("").toAbsolutePath());
    }

    public Main(Path workspace) {
        this.workspace = workspace;
    }

    public static void main(String[] args) {
        System.exit(new Main().execute(args));
    }

    public int execute(String... args) {
        CommandLine commandLine = new CommandLine(this);
        commandLine.addSubcommand("init", new InitCommand(workspace));
        commandLine.addSubcommand("task", new TaskCommand(workspace));
        commandLine.addSubcommand("status", new StatusCommand(workspace));
        commandLine.addSubcommand("diff", new DiffCommand(workspace));
        CommandLine checkpointCommand = new CommandLine(new CheckpointCommand(workspace));
        checkpointCommand.addSubcommand("list", new CheckpointCommand.ListCommand(workspace));
        checkpointCommand.addSubcommand("show", new CheckpointCommand.ShowCommand(workspace));
        checkpointCommand.addSubcommand("diff", new CheckpointCommand.DiffCommand(workspace));
        commandLine.addSubcommand("checkpoint", checkpointCommand);
        commandLine.addSubcommand("resume", new ResumeCommand(workspace));
        CommandLine restoreCommand = new CommandLine(new RestoreCommand(workspace));
        restoreCommand.addSubcommand("list", new RestoreCommand.ListCommand(workspace));
        restoreCommand.addSubcommand("show", new RestoreCommand.ShowCommand(workspace));
        restoreCommand.addSubcommand("rollback", new RestoreCommand.RollbackCommand(workspace));
        commandLine.addSubcommand("restore", restoreCommand);
        commandLine.addSubcommand("verify", new VerifyCommand(workspace));
        return commandLine.execute(args);
    }

    public void run() {
        System.out.println("CX 0.4.0");
        System.out.println("使用 cx --help 查看命令。");
    }
}
