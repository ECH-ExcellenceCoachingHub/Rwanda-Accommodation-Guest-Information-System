"use server";

import { redirect } from "next/navigation";
import type { components } from "@/api/schema";
import { optionalText, problemToFormState, text, type FormState } from "@/lib/forms";
import { ApiError } from "@/server/api";
import { publicApi, unwrapPublic } from "@/server/public-api";
import { limitClient } from "@/server/ratelimit";
import { NOTICE_VERSION, QR_TOKEN } from "./data";
import { clearSession, readSession, tokenHash, writeReceipt, writeSession } from "./session";

type Details = components["schemas"]["DetailsRequest"];

/**
 * Public server actions of the guest registration pages. They talk to the API's public endpoints
 * only, are limited per client address, and keep the API's secrets in httpOnly cookies.
 */

function minutes(seconds: number) {
  return Math.max(1, Math.ceil(seconds / 60));
}

export async function startRegistration(token: string, _prev: FormState, form: FormData): Promise<FormState> {
  if (!QR_TOKEN.test(token)) return { status: "error", message: "This QR code is not valid." };
  if (text(form, "notice") !== NOTICE_VERSION) {
    return { status: "error", message: "Please confirm that you have read the privacy notice.",
      fieldErrors: { notice: "Tick the box to continue." } };
  }
  const limit = await limitClient("qr-open", 20, 3600);
  if (!limit.allowed) {
    return { status: "error", message: `Too many attempts from this device. Try again in ${minutes(limit.retryAfterSeconds)} minutes or register at reception.` };
  }
  try {
    const s = unwrapPublic(await publicApi().POST("/api/v1/public/registration/sessions", { body: { token } }));
    if (s.consentVersion !== NOTICE_VERSION) {
      return { status: "error", message: "The privacy notice has changed. Please reload the page." };
    }
    await writeSession({
      tokenHash: tokenHash(token),
      sessionId: s.sessionId ?? "",
      secret: s.secret ?? "",
      expiresAt: s.expiresAt ?? new Date(Date.now() + 30 * 60_000).toISOString(),
      consentVersion: s.consentVersion ?? NOTICE_VERSION,
      facility: { name: s.facility?.name, facilityCode: s.facility?.facilityCode, districtName: s.facility?.districtName },
    });
  } catch (e) {
    if (e instanceof ApiError) {
      if (e.status === 404) return { status: "error", message: "This QR code is not valid any more. Please ask at reception." };
      if (e.status === 429) return { status: "error", message: "This QR code is busy. Please try again later or register at reception." };
      return { status: "error", message: e.problem.detail ?? "Registration could not be started." };
    }
    throw e;
  }
  redirect(`/register/${token}`);
}

function details(form: FormData): Details {
  return {
    documentType: text(form, "documentType") as Details["documentType"],
    issuingCountry: text(form, "issuingCountry"),
    documentNumber: text(form, "documentNumber"),
    givenNames: optionalText(form, "givenNames"),
    surname: text(form, "surname"),
    dateOfBirth: text(form, "dateOfBirth"),
    sex: text(form, "sex") as Details["sex"],
    nationality: text(form, "nationality"),
    phone: optionalText(form, "phone"),
    email: optionalText(form, "email"),
  };
}

export async function submitRegistration(token: string, _prev: FormState, form: FormData): Promise<FormState> {
  const session = await readSession(token);
  if (!session) {
    return { status: "error", message: "This registration page has expired. Reload the page to start again." };
  }
  const limit = await limitClient("qr-submit", 10, 3600);
  if (!limit.allowed) {
    return { status: "error", message: `Too many attempts from this device. Try again in ${minutes(limit.retryAfterSeconds)} minutes or register at reception.` };
  }
  let reference: string | undefined;
  try {
    const receipt = unwrapPublic(await publicApi().POST("/api/v1/public/registration/sessions/{sessionId}/submission", {
      params: { path: { sessionId: session.sessionId } },
      body: { secret: session.secret, consentVersion: session.consentVersion, details: details(form) },
    }));
    reference = receipt.reference;
    await writeReceipt({ reference: receipt.reference ?? "", secret: session.secret }, receipt.expiresAt);
    await clearSession();
  } catch (e) {
    if (e instanceof ApiError) {
      if (e.status === 404 || e.problem.code === "self-registration.session-expired") {
        await clearSession();
        return { status: "error", message: "This registration page has expired. Reload the page to start again." };
      }
      return problemToFormState(e.problem);
    }
    throw e;
  }
  redirect(`/register/done?ref=${encodeURIComponent(reference ?? "")}`);
}
