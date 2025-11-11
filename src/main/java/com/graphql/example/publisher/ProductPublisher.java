package com.graphql.example.publisher;

import com.graphql.example.dto.ProductResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Sinks;

/**
 * A simple, in‑memory, multi‑cast sink that publishes ProductResponse
 * instances whenever a new product is created.
 *
 * In a production system you would replace this with a proper message
 * broker (Kafka, RabbitMQ, Redis…) but for a demo a Reactor sink is
 * more than enough.
 */
@Component
@Slf4j
public class ProductPublisher {

    /** Multicast sink – all subscribers receive the same events. */
//    private final Sinks.Many<ProductResponse> sink =
//            Sinks.many().multicast().directAllOrNothing(); // back‑pressure aware. FAIL_ZERO_SUBSCRIBER

    /** Multicast sink that never fails when there are zero subscribers */
    private final Sinks.Many<ProductResponse> sink =
            Sinks.many().multicast().directBestEffort();

    /**
     * Called by the mutation to publish a newly created product.
     */
    public void publish(ProductResponse product) {
        Sinks.EmitResult result = sink.tryEmitNext(product);
        if (result.isFailure() && result != Sinks.EmitResult.FAIL_ZERO_SUBSCRIBER) {
            log.warn("Failed to emit productCreated event: {}", result);
        }
    }

    /**
     * Returns a cold {@code Flux} that each subscriber can listen to.
     */
    public reactor.core.publisher.Flux<ProductResponse> getFlux() {
        // Turn the sink into a Flux that replays events to new subscribers.
        return sink.asFlux();
    }
}
