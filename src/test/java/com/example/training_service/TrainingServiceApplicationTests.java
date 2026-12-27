package com.example.training_service;

import com.example.training_service.outbox.OutboxEventRepository;
import com.example.training_service.repository.ExerciseRepository;
import com.example.training_service.repository.ExerciseSetRepository;
import com.example.training_service.repository.TrainingCabinetRepository;
import com.example.training_service.repository.TrainingRepository;
import com.example.training_service.repository.UserRepository;
import com.example.training_service.service.RefreshTokenService;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=" +
                "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration," +
                "org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration," +
                "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration," +
                "org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration," +
                "org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration," +
                "org.springframework.boot.autoconfigure.data.redis.RedisReactiveAutoConfiguration," +
                "org.springframework.boot.data.redis.autoconfigure.DataRedisReactiveAutoConfiguration," +
                "org.springframework.boot.autoconfigure.data.redis.RedisRepositoriesAutoConfiguration," +
                "org.springframework.boot.autoconfigure.cache.CacheAutoConfiguration," +
                "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration",
                "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration",
        "spring.kafka.bootstrap-servers=",
        "management.tracing.sampling.probability=0",
        "management.health.redis.enabled=false",
        "auth.jwt.secret=test-only-jwt-secret-with-at-least-32-bytes"
})
@ActiveProfiles("test")
class TrainingServiceApplicationTests {

    @Autowired
    private Tracer tracer;

    @MockitoBean
    private TrainingRepository trainingRepository;

    @MockitoBean
    private ExerciseSetRepository exerciseSetRepository;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    @MockitoBean
    private ExerciseRepository exerciseRepository;

    @MockitoBean
    private OutboxEventRepository outboxEventRepository;

    @MockitoBean
    private TrainingCabinetRepository trainingCabinetRepository;

    @MockitoBean
    private RedisConnectionFactory redisConnectionFactory;

    @MockitoBean
    private KafkaTemplate<String, Object> kafkaTemplate;

    @MockitoBean
    private KafkaTemplate<String, String> outboxKafkaTemplate;

    @MockitoBean
    private KafkaProperties kafkaProperties;

    @MockitoBean(name = "sagaKafkaListenerContainerFactory")
    private ConcurrentKafkaListenerContainerFactory<String, String> sagaKafkaListenerContainerFactory;

    @Test
    void contextLoads() {
        assertNotNull(tracer);
    }
}
