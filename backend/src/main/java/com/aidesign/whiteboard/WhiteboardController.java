package com.aidesign.whiteboard;

import com.aidesign.common.exception.DomainException;
import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.SecurityUtils;
import com.aidesign.common.storage.StorageService;
import com.aidesign.common.storage.StorageService.StoredImage;
import com.aidesign.whiteboard.dto.WhiteboardRoomDto;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.Work;
import com.aidesign.work.WorkRepository;
import com.aidesign.work.WorkService;
import com.aidesign.work.WorkType;
import com.aidesign.work.dto.WorkDto;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.Instant;

@RestController
@RequestMapping("/api/whiteboard/rooms")
public class WhiteboardController {

    private static final String ROOM_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final WhiteboardRoomRepository roomRepository;
    private final RoomRuntimeRegistry registry;
    private final WhiteboardWebSocketHandler wsHandler;
    private final StorageService storageService;
    private final WorkRepository workRepository;
    private final WorkService workService;
    private final MeterRegistry meterRegistry;

    public WhiteboardController(
            WhiteboardRoomRepository roomRepository,
            RoomRuntimeRegistry registry,
            WhiteboardWebSocketHandler wsHandler,
            StorageService storageService,
            WorkRepository workRepository,
            WorkService workService,
            MeterRegistry meterRegistry) {
        this.roomRepository = roomRepository;
        this.registry = registry;
        this.wsHandler = wsHandler;
        this.storageService = storageService;
        this.workRepository = workRepository;
        this.workService = workService;
        this.meterRegistry = meterRegistry;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public WhiteboardRoomDto createRoom(@Valid @RequestBody(required = false) CreateRoomRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        int maxParticipants = (request != null && request.maxParticipants() != null)
                ? request.maxParticipants() : 6;

        String roomCode = generateUniqueRoomCode();
        WhiteboardRoom room = new WhiteboardRoom();
        room.setRoomCode(roomCode);
        room.setCreatorUserId(user.id());
        room.setMaxParticipants(maxParticipants);
        room.setStatus(WhiteboardRoomStatus.ACTIVE);
        room.setLastActivityAt(Instant.now());
        WhiteboardRoom saved = roomRepository.save(room);

        return WhiteboardRoomDto.from(saved, 0);
    }

    @GetMapping("/{roomCode}")
    @Transactional(readOnly = true)
    public WhiteboardRoomDto getRoom(@PathVariable String roomCode) {
        SecurityUtils.requireUser();
        WhiteboardRoom room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> DomainException.notFound("ROOM_NOT_FOUND", "Whiteboard room not found"));
        return WhiteboardRoomDto.from(room, registry.getParticipantCount(roomCode));
    }

    @PostMapping(value = "/{roomCode}/snapshot", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public WorkDto saveSnapshot(
            @PathVariable String roomCode,
            @RequestPart("image") MultipartFile image,
            @RequestParam("title") String title) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        WhiteboardRoom room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> DomainException.notFound("ROOM_NOT_FOUND", "Whiteboard room not found"));
        if (room.getStatus() != WhiteboardRoomStatus.ACTIVE) {
            throw DomainException.badRequest("ROOM_CLOSED", "Whiteboard room is closed");
        }
        String trimmedTitle = title == null ? "" : title.trim();
        if (trimmedTitle.isEmpty() || trimmedTitle.length() > 100) {
            throw DomainException.badRequest("INVALID_TITLE", "Title must be 1-100 characters");
        }

        StoredImage stored = storageService.storeUploadedImage(image, "whiteboard");
        Work work = new Work();
        work.setUserId(user.id());
        work.setWorkType(WorkType.WHITEBOARD_IMAGE);
        work.setTitle(trimmedTitle);
        work.setImageUrl(stored.url());
        work.setReviewStatus(ReviewStatus.PRIVATE);
        Work saved = workRepository.save(work);

        meterRegistry.counter("ai_design_works_created_total", "work_type", WorkType.WHITEBOARD_IMAGE.name()).increment();
        return workService.toDto(saved);
    }

    @PostMapping("/{roomCode}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void closeRoom(@PathVariable String roomCode) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        WhiteboardRoom room = roomRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> DomainException.notFound("ROOM_NOT_FOUND", "Whiteboard room not found"));
        if (!room.getCreatorUserId().equals(user.id())) {
            throw DomainException.forbidden("FORBIDDEN", "Only the room creator can close the room");
        }
        if (room.getStatus() != WhiteboardRoomStatus.CLOSED) {
            room.setStatus(WhiteboardRoomStatus.CLOSED);
            room.setClosedAt(Instant.now());
            roomRepository.save(room);
        }
        wsHandler.notifyRoomClosed(roomCode, "OWNER_CLOSED");
    }

    private String generateUniqueRoomCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 8; i++) {
                sb.append(ROOM_CODE_CHARS.charAt(RANDOM.nextInt(ROOM_CODE_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!roomRepository.existsByRoomCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate unique room code");
    }

    public record CreateRoomRequest(
            @Min(value = 2, message = "maxParticipants must be at least 2")
            @Max(value = 6, message = "maxParticipants must be at most 6")
            Integer maxParticipants
    ) {
    }
}
