package parksmart;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import parksmart.service.AlgorithmDemoService;
import parksmart.service.PriorityAllocationService;

class AlgorithmDemoServiceTest {
    private final AlgorithmDemoService demo = new AlgorithmDemoService(new PriorityAllocationService());

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> steps(Map<String, Object> m) { return (List<Map<String, Object>>) m.get("steps"); }

    @Test
    void hashDemoShowsRealCollisions() {
        List<Map<String, Object>> steps = steps(demo.hashDemo());
        boolean sawCollision = steps.stream().anyMatch(s -> String.valueOf(s.get("result")).contains("COLLISION"));
        assertTrue(sawCollision);
    }

    @Test
    void queueDemoShowsWrapAroundAndRejections() {
        List<Map<String, Object>> steps = steps(demo.queueDemo());
        assertTrue(steps.stream().anyMatch(s -> String.valueOf(s.get("result")).contains("wrapped")));
        assertTrue(steps.stream().anyMatch(s -> String.valueOf(s.get("result")).startsWith("Rejected")));
    }

    @Test
    void heapDemoExtractsInAscendingOrder() {
        List<Map<String, Object>> steps = steps(demo.heapDemo());
        StringBuilder order = new StringBuilder();
        for (Map<String, Object> s : steps) {
            if ("extractMin()".equals(s.get("operation"))) order.append(s.get("result")).append(';');
        }
        assertTrue(order.toString().startsWith("R1C1 (priority 1)"));
    }

    @Test
    void linearDemoReportsInspectionCounts() {
        List<Map<String, Object>> steps = steps(demo.linearSearchDemo());
        assertTrue(String.valueOf(steps.get(0).get("result")).contains("inspecting 1 space"));
        assertTrue(String.valueOf(steps.get(2).get("result")).contains("inspecting 50 space"));
    }

    @Test
    void arrayAndAllocationDemosRun() {
        assertEquals(6, steps(demo.arrayDemo()).size());
        assertNotNull(demo.allocationDemo().get("scenarios"));
        assertNotNull(demo.complexityTable().get("rows"));
    }
}
