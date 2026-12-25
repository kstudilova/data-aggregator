package aggregator.controller;

import aggregator.model.AggregatedRecord;
import aggregator.model.StartRequest;
import aggregator.service.PollingService;
import aggregator.service.SchedulerService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;

@RestController
public class PollingController {
    private final PollingService pollingService_;
    private final SchedulerService scheduler_;

    public PollingController(PollingService pollingService, SchedulerService scheduler) {
        pollingService_ = pollingService;
        scheduler_ = scheduler;
    }

    @PostMapping("/polling/start")
    public String start(@RequestBody(required = false) StartRequest request) throws IOException {
        return pollingService_.start(request);
    }

    @PostMapping("/polling/stop")
    public ResponseEntity< String > stop() {
        scheduler_.stop();

        return ResponseEntity.ok("Опрос остановлен");
    }

    @GetMapping("/polling/status")
    public Map<String, Object> status() {
        return scheduler_.status();
    }

    @GetMapping("/data")
    public List< AggregatedRecord > data(@RequestParam(name = "source", required = false) String source) throws IOException {
        return pollingService_.read(source);
    }
}