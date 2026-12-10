"use server";

import { refresh } from "next/cache";
import { redirect } from "next/navigation";
import type { components } from "@/api/schema";
import { optionalNumber, optionalText, problemToFormState, text, type FormState } from "@/lib/forms";
import { api, ApiError, unwrap } from "@/server/api";
import { requireUser } from "@/server/auth";
import { isoToKigaliLocal, kigaliLocalToIso } from "./time";

/**
 * Server actions for rooms and stays. The API decides access (facility assignment, manager role)
 * and validity; problems come back as form state.
 */

type Purpose = components["schemas"]["CheckInRequest"]["purpose"];
type RoomStatus = components["schemas"]["RoomStatusRequest"]["status"];

function failure(e: unknown): FormState {
  if (e instanceof ApiError) return problemToFormState(e.problem);
  throw e;
}

/** An optional "datetime-local" input, read as Rwanda time. Invalid input becomes a field error. */
function optionalInstant(form: FormData, name: string): { value?: string; error?: FormState } {
  const raw = optionalText(form, name);
  if (!raw) return {};
  const iso = kigaliLocalToIso(raw);
  if (!iso) return { error: { status: "error", message: "Check the highlighted field.", fieldErrors: { [name]: "Enter a valid date and time." } } };
  return { value: iso };
}

// ---- Rooms --------------------------------------------------------------------------------------

export async function createRoomCategory(facilityId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{facilityId}/room-categories", {
      params: { path: { facilityId } },
      body: {
        name: text(form, "name"),
        description: optionalText(form, "description"),
        maxOccupancy: optionalNumber(form, "maxOccupancy") ?? 0,
      },
    }));
    refresh();
    return { status: "success", message: "Room category added." };
  } catch (e) {
    return failure(e);
  }
}

export async function updateRoomCategory(facilityId: string, categoryId: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    const category = unwrap(await client.PUT("/api/v1/facilities/{facilityId}/room-categories/{categoryId}", {
      params: { path: { facilityId, categoryId } },
      body: {
        version,
        name: text(form, "name"),
        description: optionalText(form, "description"),
        maxOccupancy: optionalNumber(form, "maxOccupancy") ?? 0,
        active: text(form, "active") === "true",
      },
    }));
    refresh();
    return { status: "success", message: `Category ${category.name} saved.` };
  } catch (e) {
    return failure(e);
  }
}

export async function createRoom(facilityId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    const room = unwrap(await client.POST("/api/v1/facilities/{facilityId}/rooms", {
      params: { path: { facilityId } },
      body: {
        categoryId: text(form, "categoryId"),
        roomNumber: text(form, "roomNumber"),
        floor: optionalText(form, "floor"),
        maxOccupancy: optionalNumber(form, "maxOccupancy"),
      },
    }));
    refresh();
    return { status: "success", message: `Room ${room.roomNumber} added.` };
  } catch (e) {
    return failure(e);
  }
}

export async function changeRoomStatus(facilityId: string, roomId: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    const room = unwrap(await client.PUT("/api/v1/facilities/{facilityId}/rooms/{roomId}/status", {
      params: { path: { facilityId, roomId } },
      body: { version, status: text(form, "status") as RoomStatus },
    }));
    refresh();
    return { status: "success", message: `Room ${room.roomNumber} is now ${room.status?.toLowerCase().replaceAll("_", " ")}.` };
  } catch (e) {
    return failure(e);
  }
}

// ---- Stays --------------------------------------------------------------------------------------

export async function checkIn(facilityId: string, guestId: string, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  const at = optionalInstant(form, "checkedInAt");
  if (at.error) return at.error;
  let target: string;
  try {
    const client = await api();
    const result = unwrap(await client.POST("/api/v1/facilities/{facilityId}/stays", {
      params: { path: { facilityId } },
      body: {
        guestId,
        roomId: text(form, "roomId"),
        expectedCheckOutDate: text(form, "expectedCheckOutDate"),
        purpose: text(form, "purpose") as Purpose,
        checkedInAt: at.value,
      },
    }));
    target = `/hotel/facilities/${facilityId}/stays/${result.stay?.id}?done=checked-in`;
  } catch (e) {
    return failure(e);
  }
  redirect(target);
}

export async function changeRoom(facilityId: string, stayId: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    const result = unwrap(await client.POST("/api/v1/facilities/{facilityId}/stays/{stayId}/room-change", {
      params: { path: { facilityId, stayId } },
      body: { version, roomId: text(form, "roomId"), reason: text(form, "reason") },
    }));
    refresh();
    return { status: "success", message: `Moved to room ${result.stay?.currentRoom?.roomNumber}.` };
  } catch (e) {
    return failure(e);
  }
}

export async function checkOut(facilityId: string, stayId: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  const at = optionalInstant(form, "checkedOutAt");
  if (at.error) return at.error;
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{facilityId}/stays/{stayId}/check-out", {
      params: { path: { facilityId, stayId } },
      body: { version, checkedOutAt: at.value },
    }));
  } catch (e) {
    return failure(e);
  }
  redirect(`/hotel/facilities/${facilityId}/stays/${stayId}?done=checked-out`);
}

export async function extendStay(facilityId: string, stayId: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.PUT("/api/v1/facilities/{facilityId}/stays/{stayId}/expected-check-out", {
      params: { path: { facilityId, stayId } },
      body: { version, expectedCheckOutDate: text(form, "expectedCheckOutDate") },
    }));
    refresh();
    return { status: "success", message: "Expected check-out date updated." };
  } catch (e) {
    return failure(e);
  }
}

/**
 * Manager correction of recorded times. The inputs carry minutes only: a field left as shown keeps
 * the stored instant (seconds included) instead of being rounded.
 */
export async function correctStayTimes(facilityId: string, stayId: string, version: number,
  original: { checkedInAt?: string; checkedOutAt?: string }, _prev: FormState, form: FormData): Promise<FormState> {
  await requireUser("hotel");
  const keep = (name: "checkedInAt" | "checkedOutAt") => {
    const raw = optionalText(form, name);
    if (raw && original[name] && raw === isoToKigaliLocal(original[name])) return { value: original[name] };
    return optionalInstant(form, name);
  };
  const inAt = keep("checkedInAt");
  if (inAt.error) return inAt.error;
  const outAt = keep("checkedOutAt");
  if (outAt.error) return outAt.error;
  if (!inAt.value) {
    return { status: "error", message: "Check the highlighted field.", fieldErrors: { checkedInAt: "Enter the check-in time." } };
  }
  try {
    const client = await api();
    unwrap(await client.PUT("/api/v1/facilities/{facilityId}/stays/{stayId}/times", {
      params: { path: { facilityId, stayId } },
      body: { version, checkedInAt: inAt.value, checkedOutAt: outAt.value, reason: text(form, "reason") },
    }));
    refresh();
    return { status: "success", message: "Times corrected. The previous values are kept below." };
  } catch (e) {
    return failure(e);
  }
}

export async function voidStay(facilityId: string, stayId: string, version: number, _prev: FormState,
  form: FormData): Promise<FormState> {
  await requireUser("hotel");
  try {
    const client = await api();
    unwrap(await client.POST("/api/v1/facilities/{facilityId}/stays/{stayId}/void", {
      params: { path: { facilityId, stayId } },
      body: { version, reason: text(form, "reason") },
    }));
  } catch (e) {
    return failure(e);
  }
  redirect(`/hotel/facilities/${facilityId}/stays/${stayId}?done=voided`);
}
