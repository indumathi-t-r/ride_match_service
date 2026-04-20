package com.example.ridematch.websocket;

import com.example.ridematch.dto.DriverLocationDto;
import com.example.ridematch.dto.MatchResultDto;
import com.example.ridematch.dto.RideRequestDto;
import com.example.ridematch.service.DriverService;
import com.example.ridematch.service.MatchingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

/**
 * STOMP message handlers.
 *
 * All methods in this controller run inside Spring's STOMP thread pool.
 * Concurrency is handled at lower layers (MatchingEngine / DriverStateManager).
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class RideWebSocketController {

    private final MatchingService matchingService;
    private final DriverService driverService;

    /**
     * Client payload → /app/ride/request
     * Result broadcast → /topic/ride/match/{riderId}   (pushed from MatchingService)
     *
     * Note: we do NOT use @SendTo here because MatchingService pushes the result
     * directly to the rider-specific topic via SimpMessagingTemplate.
     * The method return type is MatchResultDto purely for REST-like callers who
     * use the REST endpoint instead.
     */
    @MessageMapping("/ride/request")
    public void handleRideRequest(@Valid RideRequestDto request,
                                   SimpMessageHeaderAccessor headerAccessor) {
        String sessionId = headerAccessor.getSessionId();
        log.info("WS ride request from session={} rider={}", sessionId, request.getRiderId());
        matchingService.processRideRequest(request);
    }

    /**
     * Client payload → /app/driver/location
     * No broadcast reply — location updates are one-way pings.
     */
    @MessageMapping("/driver/location")
    public void handleDriverLocation(@Valid DriverLocationDto dto,
                                      SimpMessageHeaderAccessor headerAccessor) {
        log.debug("WS location update from session={} driver={}",
            headerAccessor.getSessionId(), dto.getDriverId());
        driverService.handleLocationUpdate(dto);
    }
}
