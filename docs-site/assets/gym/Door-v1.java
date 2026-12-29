package com.example.gym.node;

import com.example.gym.event.Enter;
import com.example.gym.event.Leave;
import com.telamin.fluxtion.runtime.annotations.OnEventHandler;
import com.telamin.fluxtion.runtime.audit.EventLogNode;
import com.telamin.fluxtion.runtime.output.SinkPublisher;

/** Decides each tap at the door, asking members and occupancy, and writes every decision with its reason. */
public class Door extends EventLogNode {

    /** One output line per door event. */
    public record Decision(String action, String member, String name, boolean paid, int inside, String decision, String reason) {}

    public SinkPublisher<Object> sinkOutput = new SinkPublisher<>("output");
    private final Members members;
    private final Occupancy occupancy;

    public Door(Members members, Occupancy occupancy) {
        this.members = members;
        this.occupancy = occupancy;
    }

    @OnEventHandler
    public boolean onEnter(Enter enter) {
        String id = enter.memberId();
        boolean paid = members.isPaid(id);
        String decision = "REFUSED";
        String reason;
        if (!members.isMember(id)) reason = "not a member";
        else if (!paid) reason = "not paid";
        else if (occupancy.full()) reason = "full: " + occupancy.inside() + " of " + Occupancy.CAPACITY + " inside";
        else {
            occupancy.admit();
            decision = "ADMITTED";
            reason = "paid and room inside";
        }
        publish("ENTER", id, paid, decision, reason);
        return false;
    }

    @OnEventHandler
    public boolean onLeave(Leave leave) {
        publish("LEAVE", leave.memberId(), members.isPaid(leave.memberId()), "LEFT", "member left");
        return false;
    }

    private void publish(String action, String id, boolean paid, String decision, String reason) {
        int inside = occupancy.inside();
        auditLog.info("member", id).info("paid", paid).info("inside", inside).info("decision", decision).info("reason", reason);
        sinkOutput.publish(new Decision(action, id, members.name(id), paid, inside, decision, reason));
    }
}
