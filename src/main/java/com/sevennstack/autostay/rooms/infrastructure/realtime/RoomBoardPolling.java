package com.sevennstack.autostay.rooms.infrastructure.realtime;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RoomBoardPolling {
    private final RoomBoardStream roomBoardStream;

    public RoomBoardPolling(RoomBoardStream roomBoardStream) {
        this.roomBoardStream = roomBoardStream;
    }

    @Scheduled(fixedDelayString = "${app.board.poll-interval:2s}")
    public void refresh() {
        roomBoardStream.refresh();
    }
}
