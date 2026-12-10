"use client";

import { useActionState } from "react";
import { SelectField, TextAreaField, TextField } from "@/components/ui/Field";
import { FormMessage, SubmitButton } from "@/components/ui/FormBits";
import { initialFormState, type FormState } from "@/lib/forms";
import { isoToKigaliLocal } from "./time";
import {
  changeRoom, changeRoomStatus, checkIn, checkOut, correctStayTimes, createRoom, createRoomCategory, extendStay,
  updateRoomCategory, voidStay,
} from "./actions";

type Option = { value: string; label: string };
type RoomOption = { id?: string; roomNumber?: string; categoryName?: string; occupants?: number; maxOccupancy?: number };

function useForm(action: (prev: FormState, form: FormData) => Promise<FormState>) {
  const [state, run] = useActionState<FormState, FormData>(action, initialFormState);
  return { state, run, err: (n: string) => state.fieldErrors?.[n] };
}

function roomLabel(r: RoomOption): string {
  return `${r.roomNumber} · ${r.categoryName ?? "Room"} · ${r.occupants ?? 0}/${r.maxOccupancy} occupied`;
}

function RoomSelect({ rooms, error }: { rooms: RoomOption[]; error?: string }) {
  return (
    <SelectField label="Room" name="roomId" required defaultValue="" error={error}>
      <option value="" disabled>Choose a room…</option>
      {rooms.map((r) => <option key={r.id} value={r.id}>{roomLabel(r)}</option>)}
    </SelectField>
  );
}

// ---- Rooms --------------------------------------------------------------------------------------

export function RoomCategoryForm({ facilityId }: { facilityId: string }) {
  const { state, run, err } = useForm(createRoomCategory.bind(null, facilityId));
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <TextField label="Name" name="name" required maxLength={100} placeholder="e.g. Standard double" error={err("name")} />
        <TextField label="Guests per room" name="maxOccupancy" type="number" required min={1} max={20} defaultValue={2}
          error={err("maxOccupancy")} />
        <TextField label="Description (optional)" name="description" maxLength={500} error={err("description")} />
      </div>
      <SubmitButton variant="secondary">Add category</SubmitButton>
    </form>
  );
}

export function RoomCategoryEditForm({ facilityId, category }: {
  facilityId: string;
  category: { id: string; version: number; name: string; description?: string; maxOccupancy: number; active: boolean };
}) {
  const { state, run, err } = useForm(updateRoomCategory.bind(null, facilityId, category.id, category.version));
  const id = (n: string) => `${n}-${category.id}`;
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-4">
        <TextField label="Name" id={id("name")} name="name" required maxLength={100} defaultValue={category.name} error={err("name")} />
        <TextField label="Guests per room" id={id("maxOccupancy")} name="maxOccupancy" type="number" required min={1} max={20}
          defaultValue={category.maxOccupancy} error={err("maxOccupancy")} hint="For new rooms; existing rooms keep theirs." />
        <TextField label="Description" id={id("description")} name="description" maxLength={500}
          defaultValue={category.description} error={err("description")} />
        <SelectField label="Use for new rooms" id={id("active")} name="active" defaultValue={String(category.active)}>
          <option value="true">Active</option>
          <option value="false">Inactive</option>
        </SelectField>
      </div>
      <SubmitButton variant="secondary">Save category</SubmitButton>
    </form>
  );
}

export function RoomForm({ facilityId, categories }: { facilityId: string; categories: Option[] }) {
  const { state, run, err } = useForm(createRoom.bind(null, facilityId));
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-4">
        <TextField label="Room number" name="roomNumber" required maxLength={16} pattern="[A-Za-z0-9\-]+"
          hint="Letters, digits and dashes" error={err("roomNumber")} />
        <SelectField label="Category" name="categoryId" required defaultValue="" error={err("categoryId")}>
          <option value="" disabled>Choose…</option>
          {categories.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
        </SelectField>
        <TextField label="Floor (optional)" name="floor" maxLength={16} error={err("floor")} />
        <TextField label="Guests (optional)" name="maxOccupancy" type="number" min={1} max={20}
          hint="Defaults to the category" error={err("maxOccupancy")} />
      </div>
      <SubmitButton variant="secondary">Add room</SubmitButton>
    </form>
  );
}

const ROOM_STATUSES: Option[] = [
  { value: "AVAILABLE", label: "Available" },
  { value: "OUT_OF_SERVICE", label: "Out of service" },
  { value: "RETIRED", label: "Retired (permanent)" },
];

export function RoomStatusForm({ facilityId, roomId, roomNumber, version, current }: {
  facilityId: string; roomId: string; roomNumber: string; version: number; current: string;
}) {
  const { state, run } = useForm(changeRoomStatus.bind(null, facilityId, roomId, version));
  return (
    <form action={run} className="flex flex-wrap items-end gap-2">
      <div className="w-44">
        <SelectField label={`Status of room ${roomNumber}`} id={`status-${roomId}`} name="status" defaultValue={current}>
          {ROOM_STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
        </SelectField>
      </div>
      <SubmitButton variant="secondary" pendingLabel="Saving…">Set</SubmitButton>
      {state.status !== "idle" && <div className="w-full"><FormMessage state={state} /></div>}
    </form>
  );
}

// ---- Stays --------------------------------------------------------------------------------------

export function CheckInForm({ facilityId, guestId, rooms, purposes, today, defaultCheckOut, nowLocal }: {
  facilityId: string; guestId: string; rooms: RoomOption[]; purposes: Option[];
  today: string; defaultCheckOut: string; nowLocal: string;
}) {
  const { state, run, err } = useForm(checkIn.bind(null, facilityId, guestId));
  return (
    <form action={run} className="space-y-5">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <RoomSelect rooms={rooms} error={err("roomId")} />
        <TextField label="Expected check-out" name="expectedCheckOutDate" type="date" required min={today}
          defaultValue={defaultCheckOut} error={err("expectedCheckOutDate")} />
        <SelectField label="Purpose of stay" name="purpose" required defaultValue="" error={err("purpose")}>
          <option value="" disabled>Choose…</option>
          {purposes.map((p) => <option key={p.value} value={p.value}>{p.label}</option>)}
        </SelectField>
      </div>
      <div className="sm:w-1/3">
        <TextField label="Arrival time (only if not now)" name="checkedInAt" type="datetime-local" max={nowLocal}
          error={err("checkedInAt")}
          hint="Rwanda time. Leave empty for now. Earlier arrivals are recorded as late entries." />
      </div>
      <SubmitButton pendingLabel="Checking in…">Check in</SubmitButton>
    </form>
  );
}

export function RoomChangeForm({ facilityId, stayId, version, rooms }: {
  facilityId: string; stayId: string; version: number; rooms: RoomOption[];
}) {
  const { state, run, err } = useForm(changeRoom.bind(null, facilityId, stayId, version));
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <RoomSelect rooms={rooms} error={err("roomId")} />
      <TextField label="Reason for the move" id="change-reason" name="reason" required minLength={3} maxLength={500} error={err("reason")} />
      <SubmitButton variant="secondary" pendingLabel="Moving…">Move guest</SubmitButton>
    </form>
  );
}

export function ExtendStayForm({ facilityId, stayId, version, current, today }: {
  facilityId: string; stayId: string; version: number; current: string; today: string;
}) {
  const { state, run, err } = useForm(extendStay.bind(null, facilityId, stayId, version));
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <TextField label="Expected check-out" name="expectedCheckOutDate" type="date" required min={today}
        defaultValue={current} error={err("expectedCheckOutDate")} />
      <SubmitButton variant="secondary">Update date</SubmitButton>
    </form>
  );
}

export function CheckOutForm({ facilityId, stayId, version, nowLocal }: {
  facilityId: string; stayId: string; version: number; nowLocal: string;
}) {
  const { state, run, err } = useForm(checkOut.bind(null, facilityId, stayId, version));
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <TextField label="Departure time (only if not now)" name="checkedOutAt" type="datetime-local" max={nowLocal}
        error={err("checkedOutAt")} hint="Rwanda time. Leave empty for now." />
      <SubmitButton pendingLabel="Checking out…">Check out</SubmitButton>
    </form>
  );
}

export function CorrectTimesForm({ facilityId, stayId, version, checkedInAt, checkedOutAt, nowLocal }: {
  facilityId: string; stayId: string; version: number; checkedInAt?: string; checkedOutAt?: string; nowLocal: string;
}) {
  const { state, run, err } = useForm(correctStayTimes.bind(null, facilityId, stayId, version, { checkedInAt, checkedOutAt }));
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <TextField label="Check-in time" id="correct-checkedInAt" name="checkedInAt" type="datetime-local" required
          max={nowLocal} defaultValue={isoToKigaliLocal(checkedInAt)} error={err("checkedInAt")} hint="Rwanda time" />
        {checkedOutAt && (
          <TextField label="Check-out time" id="correct-checkedOutAt" name="checkedOutAt" type="datetime-local" required
            max={nowLocal} defaultValue={isoToKigaliLocal(checkedOutAt)} error={err("checkedOutAt")} hint="Rwanda time" />
        )}
      </div>
      <TextAreaField label="Reason for the correction" id="correct-reason" name="reason" required minLength={5} maxLength={500}
        rows={2} error={err("reason")} />
      <SubmitButton variant="secondary" pendingLabel="Saving…">Save correction</SubmitButton>
    </form>
  );
}

export function VoidStayForm({ facilityId, stayId, version }: { facilityId: string; stayId: string; version: number }) {
  const { state, run, err } = useForm(voidStay.bind(null, facilityId, stayId, version));
  return (
    <form action={run} className="space-y-4">
      <FormMessage state={state} />
      <TextAreaField label="Reason for voiding" id="void-reason" name="reason" required minLength={5} maxLength={500} rows={2} error={err("reason")}
        hint="The stay is kept for audit and marked void; it no longer counts in reports." />
      <SubmitButton variant="danger" pendingLabel="Voiding…">Void this stay</SubmitButton>
    </form>
  );
}
