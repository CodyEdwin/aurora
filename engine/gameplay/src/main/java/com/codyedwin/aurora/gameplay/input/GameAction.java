package com.codyedwin.aurora.gameplay.input;

/** Logical player actions, decoupled from physical keys/buttons so KBM, touch and scripts share one path. */
public enum GameAction {
    MOVE_FORWARD, MOVE_BACK, MOVE_LEFT, MOVE_RIGHT,
    SPRINT, JUMP, CROUCH, DASH,
    FIRE, ADS, ALT_FIRE, RELOAD,
    INTERACT, SCANNER, INVENTORY, PAUSE, CONFIRM, CANCEL
}
