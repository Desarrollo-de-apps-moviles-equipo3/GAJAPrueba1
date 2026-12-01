package com.example.gaja_prueba1.model

import com.example.gaja_prueba1.data.remote.BloqueoDto
import com.example.gaja_prueba1.validation.ReservationValidator

/**
 * Lo que hay que hacer en el servicio para que los horarios bloqueados de un día queden como el admin los marcó.
 * [affected] son reservas activas que se cruzan con los horarios que quedarán bloqueados.
 */
data class BlockPlan(
    val toCreate: List<String>,
    val toDelete: List<BloqueoDto>,
    val affected: List<Booking>,
    val toMarkAffected: List<Booking>,
    val toUnmarkAffected: List<Booking>
) {
    val hasChanges: Boolean get() = toCreate.isNotEmpty() || toDelete.isNotEmpty() ||
            toMarkAffected.isNotEmpty() || toUnmarkAffected.isNotEmpty()
}

object BlockPlanner {

    /** Horarios de [day] que hoy ya están bloqueados. */
    fun initialChecked(space: Space, day: String, blocks: List<BloqueoDto>): Set<String> =
        ReservationValidator.SLOTS.filter { SpaceAvailability.blockFor(space, day, it, blocks) != null }.toSet()

    fun plan(
        space: Space,
        day: String,
        checked: Set<String>,
        blocks: List<BloqueoDto>,
        reservations: List<Booking>
    ): BlockPlan {
        val dayBlocks = blocks.filter { it.spaceId == space.id && it.date == day }
        val toDelete = dayBlocks.filter { block ->
            ReservationValidator.SLOTS.any { hour ->
                ReservationValidator.overlaps(block.timeSlot.trim(), hour) && hour !in checked
            }
        }
        val toCreate = checked.filter { hour ->
            dayBlocks.none { block ->
                block !in toDelete && ReservationValidator.overlaps(block.timeSlot.trim(), hour)
            }
        }
        val dayReservations = reservations.filter { it.space == space.name && it.date == day }
        val affected = dayReservations.filter { booking ->
            checked.any { blockedHour -> ReservationValidator.overlaps(booking.timeSlot.trim(), blockedHour) }
        }
        val affectedIds = affected.mapNotNull { it.reservationId }.toSet()
        val toMarkAffected = dayReservations.filter {
            it.reservationId != null && it.reservationId in affectedIds && !it.affectedByBlock
        }
        val toUnmarkAffected = dayReservations.filter {
            it.reservationId != null && it.reservationId !in affectedIds && it.affectedByBlock
        }
        return BlockPlan(toCreate, toDelete, affected, toMarkAffected, toUnmarkAffected)
    }
}
