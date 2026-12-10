import Link from "next/link";
import type { ReactNode } from "react";
import { Alert } from "@/components/ui/Feedback";
import { Logo } from "@/components/brand/Logo";
import { formatDateTime } from "@/lib/format";
import { kigaliToday } from "@/features/hotelops/time";
import { currentSession, getPublicCountries, myRegistration, NOTICE_VERSION, QR_TOKEN } from "./data";
import { PrivacyNotice } from "./notice";
import { DetailsForm, StartForm } from "./RegistrationForms";

/** Phone-first frame for the public guest pages: no portal navigation, nothing to install. */
function GuestFrame({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-screen flex-col bg-[#f5f7f6]">
      <div className="flag-rule" aria-hidden />
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto max-w-lg px-4 py-3"><Logo size={34} /></div>
      </header>
      <main id="main" className="mx-auto w-full max-w-lg flex-1 px-4 py-6">{children}</main>
      <footer className="border-t border-slate-200 bg-white">
        <p className="mx-auto max-w-lg px-4 py-4 text-xs text-slate-500">
          RAGIS development build. All data in this environment is synthetic.
        </p>
      </footer>
    </div>
  );
}

function Title({ children, sub }: { children: ReactNode; sub?: ReactNode }) {
  return (
    <div className="mb-5">
      <h1 className="text-2xl font-semibold text-navy-900">{children}</h1>
      {sub && <p className="mt-1 text-sm text-slate-600">{sub}</p>}
    </div>
  );
}

/** /register/[token] - the page a facility's QR code opens. */
export async function RegisterPage({ params }: { params: Promise<{ token: string }> }) {
  const { token } = await params;
  if (!QR_TOKEN.test(token)) {
    return (
      <GuestFrame>
        <Title>Guest registration</Title>
        <Alert tone="warning" title="This QR code is not valid">Please register at reception.</Alert>
      </GuestFrame>
    );
  }
  const session = await currentSession(token);
  if (!session) {
    return (
      <GuestFrame>
        <Title sub="Enter your details on your phone before you reach reception.">Guest registration</Title>
        <section className="mb-6 rounded-lg border border-slate-200 bg-white p-4">
          <h2 className="mb-3 text-sm font-semibold text-navy-900">Privacy notice</h2>
          <PrivacyNotice />
        </section>
        <StartForm token={token} noticeVersion={NOTICE_VERSION} />
      </GuestFrame>
    );
  }
  const countries = await getPublicCountries();
  const f = session.facility;
  return (
    <GuestFrame>
      <Title sub={<>{[f.districtName, f.facilityCode].filter(Boolean).join(" · ")}<br />This page stays open until {formatDateTime(session.expiresAt)}.</>}>
        {f.name ?? "Guest registration"}
      </Title>
      <div className="mb-5">
        <Alert tone="info">Online details are not an identity check. Reception compares them with your document when you arrive.</Alert>
      </div>
      <DetailsForm token={token} countries={countries} today={kigaliToday()} />
    </GuestFrame>
  );
}

const STATUS_TEXT: Record<string, { title: string; body: string; tone: "success" | "info" | "warning" }> = {
  PENDING: { title: "Details received", body: "Show this reference and your identity document at reception.", tone: "success" },
  ACCEPTED: { title: "Registration completed", body: "Reception has checked your document and recorded your registration.", tone: "success" },
  REJECTED: { title: "Not accepted online", body: "Reception could not accept these details. Please register at reception.", tone: "warning" },
  EXPIRED: { title: "Expired", body: "These details were not used in time and have been deleted. Please register at reception.", tone: "warning" },
};

/** /register/done - confirmation and status, for the device that submitted. */
export async function RegistrationDonePage() {
  const receipt = await myRegistration();
  if (!receipt) {
    return (
      <GuestFrame>
        <Title>Guest registration</Title>
        <Alert tone="info" title="No registration on this device">Scan the facility’s QR code to register, or register at reception.</Alert>
      </GuestFrame>
    );
  }
  const text = STATUS_TEXT[receipt.status ?? "PENDING"] ?? STATUS_TEXT.PENDING;
  return (
    <GuestFrame>
      <Title sub={receipt.facilityName}>{text.title}</Title>
      <div className="mb-6 rounded-lg border-2 border-navy-900 bg-white p-5 text-center">
        <p className="text-xs font-medium text-slate-600">Your reference</p>
        <p className="mt-1 font-mono text-3xl font-semibold tracking-wider text-navy-900">{receipt.reference}</p>
      </div>
      <Alert tone={text.tone}>{text.body}</Alert>
      {receipt.status === "PENDING" && (
        <p className="mt-4 text-sm text-slate-600">
          If you do not arrive by {formatDateTime(receipt.expiresAt)}, your details are deleted.{" "}
          <Link className="font-medium text-navy-700 underline" href="/register/done">Refresh status</Link>
        </p>
      )}
    </GuestFrame>
  );
}
