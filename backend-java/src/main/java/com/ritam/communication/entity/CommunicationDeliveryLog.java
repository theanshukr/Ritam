package com.ritam.communication.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "communication_delivery_logs")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class CommunicationDeliveryLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "communication_id", nullable = false)
    private UUID communicationId;

    @Column(nullable = false)
    private String channel;

    @Column(name = "delivery_status", nullable = false)
    private String deliveryStatus;

    @Column(name = "provider_message", columnDefinition = "TEXT")
    private String providerMessage;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;
}
