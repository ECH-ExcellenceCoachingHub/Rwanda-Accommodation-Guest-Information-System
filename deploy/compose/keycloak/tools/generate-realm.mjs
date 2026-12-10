// Generates deploy/compose/keycloak/realm-ragis.json (development realm, synthetic users only).
import { writeFileSync } from 'node:fs';

const out = process.argv[2];

const adminOnly = { view: ['admin'], edit: ['admin'] };
const userProfile = {
  attributes: [
    { name: 'username', displayName: 'Username', validations: { length: { min: 3, max: 255 }, 'username-prohibited-characters': {}, 'up-username-not-idn-homograph': {} }, permissions: { view: ['admin', 'user'], edit: ['admin'] }, multivalued: false },
    { name: 'email', displayName: 'Email', validations: { email: {}, length: { max: 255 } }, required: { roles: ['user'] }, permissions: { view: ['admin', 'user'], edit: ['admin'] }, multivalued: false },
    { name: 'firstName', displayName: 'First name', validations: { length: { max: 255 }, 'person-name-prohibited-characters': {} }, required: { roles: ['user'] }, permissions: { view: ['admin', 'user'], edit: ['admin', 'user'] }, multivalued: false },
    { name: 'lastName', displayName: 'Last name', validations: { length: { max: 255 }, 'person-name-prohibited-characters': {} }, required: { roles: ['user'] }, permissions: { view: ['admin', 'user'], edit: ['admin', 'user'] }, multivalued: false },
    { name: 'institution', displayName: 'Institution', validations: { options: { options: ['HOTEL', 'RNP', 'RRA', 'PLATFORM'] } }, permissions: adminOnly, multivalued: false, group: 'ragis' },
    { name: 'jurisdiction_province', displayName: 'Jurisdiction province', validations: { length: { max: 64 } }, permissions: adminOnly, multivalued: false, group: 'ragis' },
    { name: 'jurisdiction_district', displayName: 'Jurisdiction district', validations: { length: { max: 64 } }, permissions: adminOnly, multivalued: false, group: 'ragis' },
  ],
  groups: [
    { name: 'user-metadata', displayHeader: 'User metadata', displayDescription: 'Attributes, which refer to user metadata' },
    { name: 'ragis', displayHeader: 'RAGIS access scope', displayDescription: 'Institution and jurisdiction used for attribute-based access control. Admin-managed only.' },
  ],
};

const roles = [
  ['HOTEL_MANAGER', 'Manages a facility: rooms, staff, reports.'],
  ['HOTEL_RECEPTIONIST', 'Registers guests and manages stays at assigned facilities.'],
  ['RNP_OFFICER', 'RNP operational officer, limited to jurisdiction.'],
  ['RNP_SUPERVISOR', 'RNP supervisor; approves information requests within jurisdiction.'],
  ['RRA_ANALYST', 'RRA analyst; aggregated occupancy and tax-intelligence views.'],
  ['RRA_SUPERVISOR', 'RRA supervisor; reviews discrepancy findings and requests.'],
  ['PLATFORM_ADMIN', 'Technical administration. No guest personal data access.'],
  ['SECURITY_AUDITOR', 'Read access to audit logs and security events.'],
];

const otpCredential = {
  type: 'otp',
  userLabel: 'dev-totp',
  secretData: JSON.stringify({ value: '${RAGIS_TEST_OTP_SECRET}' }),
  credentialData: JSON.stringify({ subType: 'totp', digits: 6, counter: 0, period: 30, algorithm: 'HmacSHA1' }),
};

// Fixed IDs so that development seed data (e.g. facility staff assignments) can
// reference the token `sub` claim of synthetic users deterministically.
function user(id, username, first, last, role, attrs) {
  return {
    id,
    username,
    email: `${username}@example.test`,
    emailVerified: true,
    firstName: first,
    lastName: last,
    enabled: true,
    attributes: Object.fromEntries(Object.entries(attrs).map(([k, v]) => [k, [v]])),
    realmRoles: ['default-roles-ragis', role],
    credentials: [
      { type: 'password', value: '${RAGIS_TEST_USER_PASSWORD}', temporary: false },
      otpCredential,
    ],
  };
}

const attrMapper = (name) => ({
  name,
  protocol: 'openid-connect',
  protocolMapper: 'oidc-usermodel-attribute-mapper',
  consentRequired: false,
  config: { 'user.attribute': name, 'claim.name': name, 'jsonType.label': 'String', 'id.token.claim': 'true', 'access.token.claim': 'true', 'userinfo.token.claim': 'true', 'introspection.token.claim': 'true', multivalued: 'false' },
});

const realm = {
  realm: 'ragis',
  displayName: 'RAGIS (development)',
  enabled: true,
  sslRequired: 'external',
  registrationAllowed: false,
  resetPasswordAllowed: false,
  rememberMe: false,
  loginWithEmailAllowed: false,
  duplicateEmailsAllowed: false,
  bruteForceProtected: true,
  failureFactor: 5,
  permanentLockout: false,
  waitIncrementSeconds: 60,
  maxFailureWaitSeconds: 900,
  accessTokenLifespan: 300,
  ssoSessionIdleTimeout: 1800,
  ssoSessionMaxLifespan: 36000,
  revokeRefreshToken: true,
  refreshTokenMaxReuse: 0,
  passwordPolicy: 'length(12) and digits(1) and upperCase(1) and lowerCase(1) and specialChars(1) and notUsername and passwordHistory(5)',
  otpPolicyType: 'totp',
  otpPolicyAlgorithm: 'HmacSHA1',
  otpPolicyDigits: 6,
  otpPolicyPeriod: 30,
  otpPolicyLookAheadWindow: 1,
  eventsEnabled: true,
  eventsExpiration: 2592000,
  adminEventsEnabled: true,
  adminEventsDetailsEnabled: true,
  roles: { realm: roles.map(([name, description]) => ({ name, description })) },
  requiredActions: [
    { alias: 'CONFIGURE_TOTP', name: 'Configure OTP', providerId: 'CONFIGURE_TOTP', enabled: true, defaultAction: true, priority: 10, config: {} },
  ],
  clients: [
    {
      clientId: 'ragis-api',
      name: 'RAGIS API (resource server)',
      enabled: true,
      publicClient: false,
      bearerOnly: false,
      standardFlowEnabled: false,
      implicitFlowEnabled: false,
      directAccessGrantsEnabled: false,
      serviceAccountsEnabled: false,
      secret: '${RAGIS_API_CLIENT_SECRET}',
    },
    {
      clientId: 'ragis-web',
      name: 'RAGIS Web (Next.js BFF)',
      enabled: true,
      publicClient: false,
      clientAuthenticatorType: 'client-secret',
      secret: '${RAGIS_WEB_CLIENT_SECRET}',
      standardFlowEnabled: true,
      implicitFlowEnabled: false,
      directAccessGrantsEnabled: false,
      serviceAccountsEnabled: false,
      redirectUris: ['${env.RAGIS_WEB_BASE_URL}/api/auth/callback/keycloak'],
      webOrigins: ['${env.RAGIS_WEB_BASE_URL}'],
      attributes: {
        'pkce.code.challenge.method': 'S256',
        'post.logout.redirect.uris': '${env.RAGIS_WEB_BASE_URL}/*',
        'frontchannel.logout': 'false',
      },
      protocolMappers: [
        {
          name: 'audience-ragis-api',
          protocol: 'openid-connect',
          protocolMapper: 'oidc-audience-mapper',
          consentRequired: false,
          config: { 'included.client.audience': 'ragis-api', 'id.token.claim': 'false', 'access.token.claim': 'true', 'introspection.token.claim': 'true' },
        },
        attrMapper('institution'),
        attrMapper('jurisdiction_province'),
        attrMapper('jurisdiction_district'),
      ],
    },
  ],
  components: {
    'org.keycloak.userprofile.UserProfileProvider': [
      { providerId: 'declarative-user-profile', subComponents: {}, config: { 'kc.user.profile.config': [JSON.stringify(userProfile)] } },
    ],
  },
  users: [
    user('00000000-0000-4000-8000-000000000001', 'hotel.manager', 'Test', 'Manager', 'HOTEL_MANAGER', { institution: 'HOTEL' }),
    user('00000000-0000-4000-8000-000000000002', 'hotel.receptionist', 'Test', 'Receptionist', 'HOTEL_RECEPTIONIST', { institution: 'HOTEL' }),
    user('00000000-0000-4000-8000-000000000003', 'rnp.officer', 'Test', 'Officer', 'RNP_OFFICER', { institution: 'RNP', jurisdiction_province: 'Kigali City', jurisdiction_district: 'Gasabo' }),
    user('00000000-0000-4000-8000-000000000004', 'rnp.supervisor', 'Test', 'Supervisor', 'RNP_SUPERVISOR', { institution: 'RNP', jurisdiction_province: 'Kigali City' }),
    user('00000000-0000-4000-8000-000000000005', 'rra.analyst', 'Test', 'Analyst', 'RRA_ANALYST', { institution: 'RRA' }),
    user('00000000-0000-4000-8000-000000000006', 'rra.supervisor', 'Test', 'Reviewer', 'RRA_SUPERVISOR', { institution: 'RRA' }),
    user('00000000-0000-4000-8000-000000000007', 'platform.admin', 'Test', 'Admin', 'PLATFORM_ADMIN', { institution: 'PLATFORM' }),
    user('00000000-0000-4000-8000-000000000008', 'security.auditor', 'Test', 'Auditor', 'SECURITY_AUDITOR', { institution: 'PLATFORM' }),
  ],
};

writeFileSync(out, JSON.stringify(realm, null, 2) + '\n');
console.log('written', out);
