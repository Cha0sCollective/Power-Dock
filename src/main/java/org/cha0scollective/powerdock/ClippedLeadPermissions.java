package org.cha0scollective.powerdock;

final class ClippedLeadPermissions {
    private ClippedLeadPermissions() {}

    static boolean mayEdit(HangerEditPermissions edit, CatenaryHangerBlockEntity hanger, ClippedRoute route) {
        var anchor = hanger.getBlockPos();
        if (!edit.endpoint(anchor)) return false;
        for (var part : route.parts()) if (!edit.member(anchor, part)) return false;
        return true;
    }
}
