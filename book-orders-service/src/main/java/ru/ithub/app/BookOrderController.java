package ru.ithub.app;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RestController
public class BookOrderController {

    private static final String CACHE_KEY = "book_orders:all";

    private final BookOrderRepository repo;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final RestClient buyersClient;
    private final RestClient notifyClient;

    public BookOrderController(
            BookOrderRepository repo,
            StringRedisTemplate redis,
            ObjectMapper json,
            @Value("${BUYERS_URL:http://localhost:8081}") String buyersUrl,
            @Value("${NOTIFY_URL:http://localhost:8082}") String notifyUrl) {
        this.repo = repo;
        this.redis = redis;
        this.json = json;
        this.buyersClient = RestClient.create(buyersUrl);
        this.notifyClient = RestClient.create(notifyUrl);
    }

    @GetMapping("/health")
    public Map<String, String> health() throws Exception {
        return Map.of(
                "status", "ok",
                "service", "book-orders-service",
                "instance", InetAddress.getLocalHost().getHostName());
    }

    @GetMapping("/book-orders")
    public ResponseEntity<List<BookOrder>> all() throws Exception {
        String cached = redis.opsForValue().get(CACHE_KEY);
        if (cached != null) {
            List<BookOrder> list = json.readValue(cached, new TypeReference<>() {});
            return ResponseEntity.ok().header("X-Cache", "HIT").body(list);
        }
        List<BookOrder> list = repo.findAll();
        redis.opsForValue().set(CACHE_KEY, json.writeValueAsString(list), Duration.ofSeconds(30));
        return ResponseEntity.ok().header("X-Cache", "MISS").body(list);
    }

    @PostMapping("/book-orders")
    public ResponseEntity<?> create(@RequestBody BookOrder order) {
        if (!buyerExists(order.getBuyerId())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "покупатель не найден"));
        }
        order.setId(null);
        if (order.getPaid() == null) {
            order.setPaid(false);
        }
        BookOrder saved = repo.save(order);
        redis.delete(CACHE_KEY);
        sendNotification("Новый заказ #" + saved.getId() + ": " + saved.getBookTitle()
                + " (" + saved.getCopies() + " шт.), оплата=" + saved.getPaid());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/book-orders/{id}")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody BookOrder patch) {
        return repo.findById(id)
                .<ResponseEntity<?>>map(existing -> {
                    if (patch.getBookTitle() != null) {
                        existing.setBookTitle(patch.getBookTitle());
                    }
                    if (patch.getCopies() != null) {
                        existing.setCopies(patch.getCopies());
                    }
                    if (patch.getPaid() != null) {
                        existing.setPaid(patch.getPaid());
                    }
                    BookOrder saved = repo.save(existing);
                    redis.delete(CACHE_KEY);
                    return ResponseEntity.ok(saved);
                })
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "заказ не найден")));
    }

    @DeleteMapping("/book-orders/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        if (!repo.existsById(id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "заказ не найден"));
        }
        repo.deleteById(id);
        redis.delete(CACHE_KEY);
        return ResponseEntity.noContent().build();
    }

    private boolean buyerExists(Long buyerId) {
        if (buyerId == null) {
            return false;
        }
        try {
            buyersClient.get().uri("/buyers/{id}", buyerId).retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            return false;
        }
    }

    private void sendNotification(String text) {
        try {
            notifyClient.post().uri("/notify").body(Map.of("message", text)).retrieve().toBodilessEntity();
        } catch (RestClientException ignored) {
        }
    }
}
