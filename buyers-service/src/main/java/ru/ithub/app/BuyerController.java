package ru.ithub.app;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BuyerController {

    private final BuyerRepository repo;

    public BuyerController(BuyerRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "buyers-service");
    }

    @GetMapping("/buyers")
    public List<Buyer> all() {
        return repo.findAll();
    }

    @PostMapping("/buyers")
    public ResponseEntity<Buyer> create(@RequestBody Buyer buyer) {
        buyer.setId(null);
        return ResponseEntity.status(HttpStatus.CREATED).body(repo.save(buyer));
    }

    @GetMapping("/buyers/{id}")
    public ResponseEntity<?> one(@PathVariable Long id) {
        return repo.findById(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "покупатель не найден")));
    }
}
