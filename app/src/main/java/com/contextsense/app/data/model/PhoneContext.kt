package com.contextsense.app.data.model

enum class PhoneContext(val displayName: String, val description: String) {
    DESK("Desk", "Stationary on a flat desk or table"),
    HAND_WALKING("Hand Walking", "Carried in hand while walking"),
    POCKET_WALKING("Pocket Walking", "Kept in pocket while walking"),
    MOVING_BUS("Moving Bus", "Seated inside a moving bus"),
    UNKNOWN("Unknown", "Unclassified / Transition motion")
}
