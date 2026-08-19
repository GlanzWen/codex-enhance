package com.cx.cli;

public class CommandTestProgram {
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "sleep".equals(args[0])) {
            Thread.sleep(3000L);
            return;
        }
        if (args.length > 0 && "failure".equals(args[0])) {
            System.err.println("错误详情 token=secret-value");
            System.exit(1);
        }
        System.exit(2);
    }
}
