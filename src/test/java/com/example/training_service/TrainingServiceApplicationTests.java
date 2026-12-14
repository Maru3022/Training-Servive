package com.example.training_service;

import com.example.training_service.inbox.InboxEventRepository;
import com.example.training_service.outbox.OutboxEventRepository;
import com.example.training_service.repository.ExerciseRepository;
import com.example.training_service.repository.ExerciseSetRepository;
import com.example.training_service.repository.FitnessRepository;
import com.example.training_service.repository.TrainingCabinetRepository;
import com.example.training_service.repository.TrainingRepository;
import com.example.training_service.repository.UserRepository;
import com.example.training_service.repository.WorkoutRepository;
import io.micrometer.tracing.Tracer;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=" +
                "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration," +
                "org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration," +
                "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration," +
                "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration," +
                "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration," +
                "org.springframework.boot.data.redis.autoconfigure.DataRedisReactiveAutoConfiguration," +
                "org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration," +
                "org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration," +
                "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration",
        "spring.kafka.bootstrap-servers=",
        "management.tracing.sampling.probability=0",
        "auth.jwt.secret=test-only-jwt-secret-with-at-least-32-bytes",
        "eureka.client.enabled=true",
        "eureka.client.register-with-eureka=true",
        "eureka.client.fetch-registry=false",
        "eureka.client.initial-instance-info-replication-interval-seconds=1",
        "eureka.client.eureka-server-connect-timeout-seconds=1",
        "eureka.client.eureka-server-read-timeout-seconds=1"
})
@ActiveProfiles("test")
class TrainingServiceApplicationTests {

    private static final AtomicBoolean registryAvailable = new AtomicBoolean(false);
    private static final AtomicInteger registrationAttempts = new AtomicInteger();
    private static final AtomicInteger successfulRegistrations = new AtomicInteger();
    private static final HttpServer eureka = startEureka();

    @Autowired
    private Tracer tracer;

    @MockitoBean private TrainingRepository trainingRepository;
    @MockitoBean private ExerciseSetRepository exerciseSetRepository;
    @MockitoBean private UserRepository userRepository;
    @MockitoBean private ExerciseRepository exerciseRepository;
    @MockitoBean private FitnessRepository fitnessRepository;
    @MockitoBean private WorkoutRepository workoutRepository;
    @MockitoBean private OutboxEventRepository outboxEventRepository;
    @MockitoBean private InboxEventRepository inboxEventRepository;
    @MockitoBean private TrainingCabinetRepository trainingCabinetRepository;
    @MockitoBean private RedisConnectionFactory redisConnectionFactory;
    @MockitoBean private KafkaTemplate<String, Object> kafkaTemplate;
    @MockitoBean private KafkaTemplate<String, String> outboxKafkaTemplate;
    @MockitoBean private KafkaProperties kafkaProperties;
    @MockitoBean(name = "sagaKafkaListenerContainerFactory")
    private ConcurrentKafkaListenerContainerFactory<String, String> sagaKafkaListenerContainerFactory;

    @DynamicPropertySource
    static void configureEureka(DynamicPropertyRegistry registry) {
        registry.add("eureka.client.service-url.defaultZone",
                () -> "http://127.0.0.1:" + eureka.getAddress().getPort() + "/eureka/");
    }

    @AfterAll
    static void stopEureka() {
        eureka.stop(0);
    }

    @Test
    void registersWithEurekaAndRecoversAfterTemporaryRegistryFailure() throws InterruptedException {
        assertNotNull(tracer);
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (registrationAttempts.get() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        assertTrue(registrationAttempts.get() > 0, "Eureka client never attempted registration");

        registryAvailable.set(true);
        deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        while (successfulRegistrations.get() == 0 && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        assertTrue(successfulRegistrations.get() > 0,
                "Eureka client did not retry registration after the registry recovered");
    }

    private static HttpServer startEureka() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/eureka/", exchange -> {
                if ("POST".equals(exchange.getRequestMethod())
                        && exchange.getRequestURI().getPath().matches("/eureka/apps/[^/]+")) {
                    if (registryAvailable.get()) {
                        registrationAttempts.incrementAndGet();
                        successfulRegistrations.incrementAndGet();
                        exchange.sendResponseHeaders(204, -1);
                    } else {
                        registrationAttempts.incrementAndGet();
                        exchange.sendResponseHeaders(503, -1);
                    }
                } else {
                    exchange.sendResponseHeaders(200, -1);
                }
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
