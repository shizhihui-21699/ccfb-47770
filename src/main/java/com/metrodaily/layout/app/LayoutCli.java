package com.metrodaily.layout.app;

import com.metrodaily.layout.engine.GreedySolver;
import com.metrodaily.layout.json.Json;
import com.metrodaily.layout.json.LayoutJson;
import com.metrodaily.layout.model.InvalidRequestException;
import com.metrodaily.layout.model.LayoutPlan;
import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.Page;
import com.metrodaily.layout.model.Placement;
import com.metrodaily.layout.model.Sheet;
import com.metrodaily.layout.model.SolveResult;
import com.metrodaily.layout.service.LayoutService;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Command line entry point.
 *
 * <pre>
 *   java -jar layout-service.jar request.json [--greedy]
 * </pre>
 * <p>Writes the full JSON report to stdout and a human-readable imposition summary to stderr.</p>
 */
public final class LayoutCli {

    private LayoutCli() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: layout-service <request.json> [--greedy]");
            System.exit(2);
        }
        Path input = Path.of(args[0]);
        boolean greedy = false;
        for (String arg : args) {
            if ("--greedy".equals(arg)) {
                greedy = true;
            }
        }

        try {
            Map<String, Object> raw = Json.parseObject(Files.readString(input));
            LayoutRequest request = LayoutJson.toRequest(raw);
            LayoutService service = greedy ? LayoutService.greedy() : new LayoutService();
            SolveResult result = service.allocate(request);
            System.out.println(Json.write(LayoutJson.fromResult(result)));
            System.err.println(renderSummary(result));
            if (!result.isFeasible()) {
                System.exit(1);
            }
        } catch (IllegalArgumentException | InvalidRequestException e) {
            Map<String, Object> error = new LinkedHashMap<>();
            error.put("status", "INVALID_REQUEST");
            error.put("message", e.getMessage());
            System.out.println(Json.write(error));
            System.err.println("invalid request: " + e.getMessage());
            System.exit(2);
        }
    }

    /** Human-readable edition summary with the physical sheet/colour layout. */
    public static String renderSummary(SolveResult result) {
        StringBuilder sb = new StringBuilder();
        sb.append("status   : ").append(result.status())
                .append(" (").append(result.elapsedNanos() / 1_000_000L).append(" ms, ")
                .append(result.nodesVisited()).append(" nodes)\n");
        if (result.plan() == null) {
            sb.append("result   : INFEASIBLE - ").append(result.message()).append('\n');
            return sb.toString();
        }
        LayoutPlan plan = result.plan();
        sb.append("pages    : ").append(plan.pageCount())
                .append(" (").append(plan.pageCount() / 4).append(" sheets)\n");
        sb.append("colour   : ").append(plan.colorPairsEnabled()).append(" pairs enabled, ")
                .append(plan.colorPairsNeeded()).append(" needed, ")
                .append(plan.colorWastedPages()).append(" wasted colour page(s)\n");
        sb.append("ads      : value ").append(plan.adValuePlaced()).append('/')
                .append(plan.totalAdValue());
        if (!plan.droppedAdIds().isEmpty()) {
            sb.append("; dropped ").append(plan.droppedAdIds());
        }
        sb.append('\n');
        sb.append("jumps    : ").append(plan.jumpCount()).append('\n');

        sb.append("\nsheets (outer pair / inner pair, C = colour side):\n");
        for (Sheet sheet : plan.sheets()) {
            sb.append("  sheet ").append(sheet.sheetIndex())
                    .append("  outer p").append(sheet.outerPages().get(0))
                    .append(" <-> p").append(sheet.outerPages().get(1))
                    .append(sheet.outerColor() ? " [C]" : " [B/W]")
                    .append("   inner p").append(sheet.innerPages().get(0))
                    .append(" <-> p").append(sheet.innerPages().get(1))
                    .append(sheet.innerColor() ? " [C]" : " [B/W]")
                    .append('\n');
        }

        sb.append("\npages:\n");
        for (Page page : plan.pages()) {
            sb.append("  p").append(pad(page.pageNumber()))
                    .append(page.color() ? " C " : " bw")
                    .append(" ").append(page.used()).append('/').append(page.capacity())
                    .append("  ");
            for (Placement p : page.placements()) {
                sb.append(p.itemId());
                if (p.partIndex() > 0) {
                    sb.append("(cont)");
                }
                sb.append('=').append(p.size()).append(' ');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static String pad(int n) {
        return n < 10 ? " " + n : String.valueOf(n);
    }
}
