package com.zenith.bulkEnchanter.module;

import com.zenith.feature.inventory.InventoryActionRequest;
import com.zenith.feature.inventory.actions.InventoryAction;
import com.zenith.util.RequestFuture;
import java.util.List;
import java.util.function.BooleanSupplier;
import static com.zenith.Globals.INVENTORY;

/** A completed request is only delivery; success requires stable observed postconditions. */
final class InventoryOperation {
    private final Owned request;
    private final RequestFuture future;
    private final BooleanSupplier confirmed;
    private final long deadline = System.currentTimeMillis() + 15_000;
    private int stable;
    InventoryOperation(Object owner, List<InventoryAction> actions, BooleanSupplier confirmed) {
        this.confirmed = confirmed;
        request = new Owned(InventoryActionRequest.builder().owner(owner).priority(12000).actionDelayTicks(2).actions(actions).build());
        future = INVENTORY.submit(request);
    }
    boolean tick() {
        if (System.currentTimeMillis() > deadline) throw new IllegalStateException("Inventory acknowledgment timed out");
        if (!future.isCompleted()) return false;
        if (!future.getNow()) throw new IllegalStateException("Inventory request rejected or interrupted");
        if (!confirmed.getAsBoolean()) { stable=0; return false; }
        return ++stable >= 5;
    }
    void cancel() { request.cancelled = true; }
    private static final class Owned extends InventoryActionRequest {
        private volatile boolean cancelled;
        private final int container=Items.open().getContainerId();
        Owned(InventoryActionRequest r) { super(r.getOwner(), r.getActions(), r.getPriority(), r.getActionDelayTicks()); }
        @Override protected InventoryAction next() { return cancelled || Items.open().getContainerId()!=container ? null : super.next(); }
        @Override protected InventoryAction peek() { return cancelled || Items.open().getContainerId()!=container ? null : super.peek(); }
        @Override public boolean isCompleted() { return cancelled || Items.open().getContainerId()!=container || super.isCompleted(); }
    }
}
