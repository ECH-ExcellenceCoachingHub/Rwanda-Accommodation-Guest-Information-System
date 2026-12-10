/**
 * Privacy notice shown before a guest starts self-registration. DRAFT pending legal review under
 * Law No. 058/2021 (protection of personal data and privacy): the wording must be confirmed by the
 * institutions' legal teams (see docs/architecture/assumptions.md, A-17). Changing the text requires
 * a new NOTICE_VERSION here and RAGIS_QR_CONSENT_VERSION in the API.
 */
export function PrivacyNotice({ facilityName }: { facilityName?: string }) {
  return (
    <div className="space-y-3 text-sm text-slate-700">
      <p className="text-xs font-medium text-amber-800">Draft notice for the development system. Wording subject to legal review.</p>
      <p>
        {facilityName ?? "The accommodation facility"} records the identity of every guest it accommodates. This page lets you
        enter your details before you reach reception, so check-in is quicker.
      </p>
      <ul className="list-disc space-y-1 pl-5">
        <li>We ask for your identity document details, name, date of birth, sex, nationality and, optionally, a phone number or email.</li>
        <li>Your details are encrypted and sent only to this facility. Reception staff check them against your physical document before they are recorded.</li>
        <li>Recorded guest information may be shared with authorised public authorities only as permitted by law.</li>
        <li>If reception does not process your details within 24 hours, they are deleted.</li>
        <li>You can ask reception to see or correct the details recorded about you.</li>
      </ul>
      <p>Registering online is optional. You can always register at reception instead.</p>
    </div>
  );
}
