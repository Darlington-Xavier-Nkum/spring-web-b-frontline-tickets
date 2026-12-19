package com.frontline.tickets.model;

public record Inventory(TicketType type, long issued) {
    public boolean isSoldOut() {
        return issued >= type.getCapacity();
    }
}
