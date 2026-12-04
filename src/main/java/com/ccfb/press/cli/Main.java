package com.ccfb.press.cli;

import com.ccfb.press.engine.ConstraintValidator;
import com.ccfb.press.engine.LayoutInputException;
import com.ccfb.press.engine.LayoutService;
import com.ccfb.press.engine.Violation;
import com.ccfb.press.io.EditionCodec;
import com.ccfb.press.model.Edition;
import com.ccfb.press.model.LayoutPlan;
import com.ccfb.press.report.PlanPrinter;
import com.ccfb.press.samples.SampleEditions;
import com.ccfb.press.web.LayoutHttpServer;
import com.sun.net.httpserver.HttpServer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 命令行入口:
 * <pre>
 *   java com.ccfb.press.cli.Main                      # 运行内置当晚样例,打印文本报告
 *   java com.ccfb.press.cli.Main &lt;edition.json&gt;       # 读取 JSON 需求,打印文本方案
 *   java com.ccfb.press.cli.Main &lt;edition.json&gt; --json [--out plan.json]
 *   java com.ccfb.press.cli.Main serve [port]         # 启动 HTTP 版面分配服务(默认 8080)
 * </pre>
 */
public final class Main {

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && "serve".equalsIgnoreCase(args[0])) {
            int port = args.length > 1 ? Integer.parseInt(args[1]) : 8080;
            HttpServer server = LayoutHttpServer.start(port, new LayoutService());
            System.out.println("版面分配 HTTP 服务已启动: http://127.0.0.1:" + server.getAddress().getPort()
                    + "  (POST /v1/layout, GET /health)");
            Thread.currentThread().join();
            return;
        }

        Edition edition;
        if (args.length == 0) {
            edition = SampleEditions.nightEdition();
        } else {
            Path path = Path.of(args[0]);
            if (!Files.exists(path)) {
                System.err.println("找不到输入文件: " + path.toAbsolutePath());
                System.exit(1);
            }
            String json = Files.readString(path, StandardCharsets.UTF_8);
            edition = EditionCodec.fromJson(json);
        }

        LayoutPlan plan;
        try {
            plan = new LayoutService().plan(edition);
        } catch (LayoutInputException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }

        List<Violation> violations = new ConstraintValidator().validate(edition, plan);
        if (!violations.isEmpty()) {
            System.err.println("方案校验失败:");
            violations.forEach(v -> System.err.println("  " + v));
            System.exit(3);
            return;
        }

        boolean asJson = hasFlag(args, "--json");
        String outPath = optionValue(args, "--out");
        String jsonPlan = EditionCodec.writePlan(plan);
        if (outPath != null) {
            Files.writeString(Path.of(outPath), jsonPlan, StandardCharsets.UTF_8);
            System.err.println("JSON 方案已写入: " + Path.of(outPath).toAbsolutePath());
        }
        if (asJson) {
            System.out.print(jsonPlan);
        } else {
            System.out.print(PlanPrinter.render(plan));
        }
    }

    private static boolean hasFlag(String[] args, String flag) {
        for (String a : args) {
            if (flag.equals(a)) {
                return true;
            }
        }
        return false;
    }

    private static String optionValue(String[] args, String option) {
        for (int i = 0; i < args.length - 1; i++) {
            if (option.equals(args[i])) {
                return args[i + 1];
            }
        }
        return null;
    }
}
