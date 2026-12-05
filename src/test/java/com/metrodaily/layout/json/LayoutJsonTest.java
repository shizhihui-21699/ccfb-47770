package com.metrodaily.layout.json;

import com.metrodaily.layout.model.LayoutRequest;
import com.metrodaily.layout.model.SolveResult;
import com.metrodaily.layout.service.LayoutService;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayoutJsonTest {

    private static final String REQUEST = """
            {
              "pageCapacity": 100,
              "deadlineMillis": 2000,
              "press": { "minSheets": 1, "maxSheets": 6, "colorPairCapacity": 2 },
              "articles": [
                { "id": "a1", "size": 90, "color": "COLOR_REQUIRED", "jumpable": false, "sequence": 0 },
                { "id": "a2", "size": 150, "color": "BLACK_ONLY", "jumpable": true, "sequence": 1 }
              ],
              "images": [
                { "id": "img1", "size": 40, "color": "COLOR_REQUIRED", "articleId": "a1" }
              ],
              "ads": [
                { "id": "ad1", "size": 50, "color": "BLACK_ONLY", "competitorGroup": "telco",
                  "centerSpread": false, "value": 300 }
              ]
            }
            """;

    @Test
    void requestRoundTripsThroughTheDomainModel() {
        Map<String, Object> raw = Json.parseObject(REQUEST);
        LayoutRequest request = LayoutJson.toRequest(raw);

        assertEquals(100, request.pageCapacity());
        assertEquals(2, request.articles().size());
        assertEquals("a1", request.articles().get(0).id());
        assertEquals(1, request.images().size());
        assertEquals("a1", request.images().get(0).articleId());
        assertEquals(2, request.press().colorPairCapacity());
        assertEquals(1, request.ads().size());
        assertEquals("telco", request.ads().get(0).competitorGroup());
        assertEquals(2_000_000_000L, request.deadlineNanos());
    }

    @Test
    void fullPipelineProducesSerializablePlan() {
        LayoutRequest request = LayoutJson.toRequest(Json.parseObject(REQUEST));
        SolveResult result = new LayoutService().allocate(request);
        assertTrue(result.isFeasible());

        Map<String, Object> out = LayoutJson.fromResult(result);
        assertEquals("OPTIMAL", out.get("status"));
        Map<String, Object> plan = (Map<String, Object>) out.get("plan");
        assertNotNull(plan);
        assertEquals(0, ((Number) plan.get("pageCount")).intValue() % 4);

        String json = Json.write(out);
        Map<String, Object> reparsed = Json.parseObject(json);
        Map<String, Object> reparsedPlan = (Map<String, Object>) reparsed.get("plan");
        assertEquals(((Number) plan.get("pageCount")).intValue(),
                ((Number) reparsedPlan.get("pageCount")).intValue());
        assertTrue(json.contains("a2"));
    }
}
