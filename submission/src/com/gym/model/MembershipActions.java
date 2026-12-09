package com.gym.model;

public record MembershipActions(boolean freeze, boolean unfreeze, boolean renew, boolean cancel) {

    public static MembershipActions of(MembershipStatus status) {
        MembershipStatus known = status == null ? MembershipStatus.ACTIVE : status;
        return switch (known) {
            case ACTIVE -> new MembershipActions(true, false, true, true);
            case FROZEN -> new MembershipActions(false, true, true, true);
            case EXPIRED -> new MembershipActions(false, false, true, true);
            case CANCELLED -> new MembershipActions(false, false, true, false);
        };
    }

    public MembershipActions narrowedBy(boolean allowed) {
        return allowed ? this : new MembershipActions(false, false, false, false);
    }
}
