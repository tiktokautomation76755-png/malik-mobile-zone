const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_001";
const ADMIN_EMAIL = "malikshaheen76755@gmail.com";
const CUSTOMER_A_UID = "cust_a_101";
const CUSTOMER_A_EMAIL = "ali.raza@example.pk";
const CUSTOMER_B_UID = "cust_b_202";
const CUSTOMER_B_EMAIL = "bilal.khan@example.pk";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validCustomerPayload(overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    customerCode: "SMF-2026-0001",
    fullName: "Ali Raza",
    fatherName: "Muhammad Ashraf",
    primaryPhone: "03001234567",
    cnicNumber: "35202-1234567-1",
    address: "House 14, Block B, Gulberg III, Lahore",
    customerEmail: CUSTOMER_A_EMAIL,
    customerUid: "",
    mobileBrand: "Samsung",
    mobileModel: "Galaxy A35 5G",
    imei1: "354982110456789",
    serialNumber: "R58W30ABCD1",
    deviceConditionType: "NEW",
    totalPricePkr: 115000,
    downPaymentPkr: 35000,
    remainingBalancePkr: 80000,
    totalPaidPkr: 35000,
    monthlyInstallmentPkr: 10000,
    totalInstallments: 8,
    paidInstallments: 0,
    dueDayOfMonth: 5,
    gracePeriodDays: 3,
    overdueAmountPkr: 0,
    saleDateEpochMs: Date.now() - 86400000,
    nextPaymentDateEpochMs: Date.now() + 25 * 86400000,
    finalPaymentDateEpochMs: Date.now() + 240 * 86400000,
    financingStatus: "ACTIVE",
    compatibilityTier: "FULLY_SUPPORTED",
    enrollmentMethod: "KNOX_GUARD",
    enrollmentStatus: "QR_GENERATED",
    deviceLockStatus: "UNLOCKED",
    dcaProvider: "KNOX_GUARD",
    lastOnlineEpochMs: Date.now() - 1000,
    uninstallProtected: false,
    agreementSigned: false,
    agreementVersion: "v1.0-PK",
    agreementSignedEpochMs: 0,
    gpsConsentGranted: false,
    gpsSharingActive: false,
    archived: false,
    createdByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("customers").get());
  await assertFails(unauthDb.collection("payments").get());
  await assertFails(unauthDb.collection("audit_logs").get());
  await assertFails(unauthDb.collection("dca_logs").get());
  await assertFails(unauthDb.collection("notifications").get());
  await assertFails(
    unauthDb.collection("customers").doc("cust_1").set(validCustomerPayload())
  );
});

test("Email spoofing attack with unverified admin email is rejected", async () => {
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();

  await assertFails(
    spoofDb
      .collection("customers")
      .doc("cust_spoof")
      .set(validCustomerPayload({ createdByUid: "spoof_uid" }))
  );
  await assertFails(spoofDb.collection("customers").get());
});

test("Verified Admin can create, list, and update customers, payments, logs, and config", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const created = new Date(Date.now() - 10000);
  await assertSucceeds(
    adminDb.collection("customers").doc("cust_1").set(validCustomerPayload({ createdAt: created, updatedAt: created }))
  );
  await assertSucceeds(adminDb.collection("customers").get());

  // Protected KYC document create succeeds, delete denied
  await assertSucceeds(
    adminDb
      .collection("customers")
      .doc("cust_1")
      .collection("documents")
      .doc("CNIC_FRONT")
      .set({
        customerUid: "",
        customerEmail: CUSTOMER_A_EMAIL,
        docType: "CNIC_FRONT",
        base64Data: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJ",
        sizeBytes: 44,
        protectedRecord: true,
        createdAt: created,
        updatedAt: created,
      })
  );
  await assertFails(
    adminDb.collection("customers").doc("cust_1").collection("documents").doc("CNIC_FRONT").delete()
  );

  // Payment create & verification update succeed, delete denied
  await assertSucceeds(
    adminDb.collection("payments").doc("pay_1").set({
      customerId: "cust_1",
      customerCode: "SMF-2026-0001",
      customerName: "Ali Raza",
      customerUid: "",
      customerEmail: CUSTOMER_A_EMAIL,
      amountPkr: 10000,
      paymentMethod: "BANK_TRANSFER",
      referenceNumber: "IBFT-99281",
      receiptNumber: "RCPT-2026-0001",
      installmentNumber: 1,
      verificationStatus: "VERIFIED",
      notes: "First monthly installment via Meezan Bank",
      recordedByUid: ADMIN_UID,
      verifiedByUid: ADMIN_UID,
      paidAtEpochMs: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(adminDb.collection("payments").doc("pay_1").delete());

  // Immutable audit log
  await assertSucceeds(
    adminDb.collection("audit_logs").doc("audit_1").set({
      entityType: "PAYMENT",
      entityId: "pay_1",
      action: "PAYMENT_RECORDED",
      summary: "Recorded PKR 10,000 IBFT installment #1",
      actorUid: ADMIN_UID,
      createdAt: created,
    })
  );
  await assertFails(
    adminDb.collection("audit_logs").doc("audit_1").update({ summary: "Tampered" })
  );
});

test("Customer isolation: Customer A can bind UID, sign agreement, update GPS, and query own records; cannot read Customer B or alter balance", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const created = new Date(Date.now() - 10000);
  await adminDb
    .collection("customers")
    .doc("cust_a")
    .set(validCustomerPayload({ uninstallProtected: true, createdAt: created, updatedAt: created }));
  await adminDb
    .collection("customers")
    .doc("cust_b")
    .set(
      validCustomerPayload({
        customerCode: "SMF-2026-0002",
        fullName: "Bilal Khan",
        customerEmail: CUSTOMER_B_EMAIL,
        customerUid: CUSTOMER_B_UID,
        imei1: "354982110999888",
        createdAt: created,
        updatedAt: created,
      })
    );

  const custADb = testEnv
    .authenticatedContext(CUSTOMER_A_UID, {
      email: CUSTOMER_A_EMAIL,
      email_verified: true,
    })
    .firestore();

  // Unfiltered query on top-level customers must fail for non-admin
  await assertFails(custADb.collection("customers").get());

  // Scoped email query succeeds before UID binding
  await assertSucceeds(
    custADb.collection("customers").where("customerEmail", "==", CUSTOMER_A_EMAIL).get()
  );

  // Customer A binds customerUid
  await assertSucceeds(
    custADb.collection("customers").doc("cust_a").update({
      customerUid: CUSTOMER_A_UID,
      lastOnlineEpochMs: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer A signs electronic agreement
  await assertSucceeds(
    custADb.collection("customers").doc("cust_a").update({
      agreementSigned: true,
      agreementVersion: "v1.0-PK",
      agreementSignedEpochMs: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer A updates GPS location after consent
  await assertSucceeds(
    custADb.collection("customers").doc("cust_a").update({
      gpsConsentGranted: true,
      gpsSharingActive: true,
      lastLatitude: 31.5204,
      lastLongitude: 74.3587,
      lastLocationAccuracyM: 12.5,
      lastLocationEpochMs: Date.now(),
      lastOnlineEpochMs: Date.now(),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer A CANNOT tamper with financial balance, lock status, enrollmentStatus, or uninstallProtected
  await assertFails(
    custADb.collection("customers").doc("cust_a").update({
      remainingBalancePkr: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    custADb.collection("customers").doc("cust_a").update({
      deviceLockStatus: "RELEASED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    custADb.collection("customers").doc("cust_a").update({
      enrollmentStatus: "RELEASED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    custADb.collection("customers").doc("cust_a").update({
      uninstallProtected: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer A CANNOT forge audit_logs, upload/overwrite KYC docs, or forge CUSTOMER notifications
  await assertFails(
    custADb.collection("audit_logs").doc("audit_forged").set({
      entityType: "PAYMENT",
      entityId: "pay_1",
      action: "PAYMENT_VERIFIED",
      summary: "Forged audit entry",
      actorUid: CUSTOMER_A_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    custADb.collection("customers").doc("cust_a").collection("documents").doc("CNIC_FRONT").set({
      customerUid: CUSTOMER_A_UID,
      customerEmail: CUSTOMER_A_EMAIL,
      docType: "CNIC_FRONT",
      base64Data: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJ",
      sizeBytes: 44,
      protectedRecord: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    custADb.collection("notifications").doc("notif_forged").set({
      recipientRole: "CUSTOMER",
      customerId: "cust_a",
      customerUid: CUSTOMER_A_UID,
      customerEmail: CUSTOMER_A_EMAIL,
      category: "PAYMENT_CONFIRMATION",
      title: "Fake Confirmation",
      message: "Forged payment confirmation",
      readStatus: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin CANNOT delete customer records (non-destructive archival only)
  await assertFails(adminDb.collection("customers").doc("cust_a").delete());

  // Customer A CANNOT access Customer B
  await assertFails(custADb.collection("customers").doc("cust_b").get());
  await assertFails(
    custADb.collection("customers").where("customerUid", "==", CUSTOMER_B_UID).get()
  );
});

test("Rejects shadow ghost fields, @DocumentId id field, and future timestamps", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  await assertFails(
    adminDb
      .collection("customers")
      .doc("cust_shadow")
      .set(validCustomerPayload({ id: "cust_shadow" }))
  );

  await assertFails(
    adminDb
      .collection("customers")
      .doc("cust_future")
      .set(validCustomerPayload({ createdAt: new Date(Date.now() + 60000) }))
  );
});

test("Customer can submit DISPUTE_REVIEW for own UID only, and Admin can resolve it to CUSTOMER + audit_logs", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const custADb = testEnv
    .authenticatedContext(CUSTOMER_A_UID, {
      email: CUSTOMER_A_EMAIL,
      email_verified: true,
    })
    .firestore();

  const ts = new Date(Date.now() - 2000);
  await assertSucceeds(
    custADb.collection("notifications").doc("disp_a1").set({
      recipientRole: "ADMIN",
      customerId: "cust_a",
      customerUid: CUSTOMER_A_UID,
      customerEmail: CUSTOMER_A_EMAIL,
      category: "DISPUTE_REVIEW",
      title: "SMF-2026-0001: Balance / Account Review",
      message: "Ali Raza: Easypaisa transfer sent yesterday.",
      readStatus: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Customer A cannot spoof Customer B's UID when submitting dispute
  await assertFails(
    custADb.collection("notifications").doc("disp_spoof").set({
      recipientRole: "ADMIN",
      customerId: "cust_b",
      customerUid: CUSTOMER_B_UID,
      customerEmail: CUSTOMER_B_EMAIL,
      category: "DISPUTE_REVIEW",
      title: "Spoof",
      message: "Attempted spoof",
      readStatus: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin marks dispute reviewed, creates CUSTOMER reply, and writes immutable audit log
  await assertSucceeds(
    adminDb.collection("notifications").doc("disp_a1").update({
      readStatus: true,
      category: "DISPUTE_REVIEWED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("notifications").doc("disp_reply_a1").set({
      recipientRole: "CUSTOMER",
      customerId: "cust_a",
      customerUid: CUSTOMER_A_UID,
      customerEmail: CUSTOMER_A_EMAIL,
      category: "DISPUTE_RESOLVED",
      title: "Review Update: Adjustment Applied",
      message: "Receipt verified and balance updated.",
      readStatus: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("audit_logs").doc("audit_disp_1").set({
      entityType: "DISPUTE",
      entityId: "disp_a1",
      action: "DISPUTE_REVIEWED",
      summary: "Adjustment Applied for ali.raza@example.pk",
      actorUid: ADMIN_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Business contact settings allow Admin writes, Customer reads, and reject Customer tampering", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const custADb = testEnv
    .authenticatedContext(CUSTOMER_A_UID, {
      email: CUSTOMER_A_EMAIL,
      email_verified: true,
    })
    .firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const ts = new Date(Date.now() - 2000);
  await assertSucceeds(
    adminDb.collection("business_settings").doc("contact").set({
      shopName: "Malik Mobile Zone",
      ownerName: "Shoaib Jameel",
      ownerPhone: "03340727275",
      jazzCashTitle: "Muhammad Jameel",
      jazzCashNumber: "03017431791",
      easyPaisaTitle: "Shoaib Jameel",
      easyPaisaNumber: "03157947021",
      supportNote: "Share TID for receipt verification.",
      masterPinHash: "abcd1234$0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
      updatedByUid: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin can update masterPinHash and shopName
  await assertSucceeds(
    adminDb.collection("business_settings").doc("contact").update({
      shopName: "Malik Mobile Zone Lahore",
      masterPinHash: "beef9999$fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210",
      updatedByUid: ADMIN_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer can read official contact/payment settings, cannot tamper or delete
  await assertSucceeds(custADb.collection("business_settings").doc("contact").get());
  await assertFails(
    custADb.collection("business_settings").doc("contact").update({
      jazzCashNumber: "03000000000",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    custADb.collection("business_settings").doc("contact").update({
      masterPinHash: "tampered$000",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(adminDb.collection("business_settings").doc("contact").delete());
  await assertFails(unauthDb.collection("business_settings").doc("contact").get());
});

test("Admin can suspend customer portalAccessEnabled; Customer cannot tamper with portalAccessEnabled", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const custADb = testEnv
    .authenticatedContext(CUSTOMER_A_UID, {
      email: CUSTOMER_A_EMAIL,
      email_verified: true,
    })
    .firestore();

  const created = new Date(Date.now() - 5000);
  await assertSucceeds(
    adminDb.collection("customers").doc("cust_portal").set(
      validCustomerPayload({
        customerUid: CUSTOMER_A_UID,
        portalAccessEnabled: true,
        createdAt: created,
        updatedAt: created,
      })
    )
  );

  // Admin can suspend portal access
  await assertSucceeds(
    adminDb.collection("customers").doc("cust_portal").update({
      portalAccessEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer cannot re-enable portalAccessEnabled themselves
  await assertFails(
    custADb.collection("customers").doc("cust_portal").update({
      portalAccessEnabled: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("RBAC on /admins: OWNER can grant/revoke STAFF; STAFF can update own displayName only and cannot escalate privileges", async () => {
  const STAFF_UID = "staff_admin_777";
  const STAFF_EMAIL = "staff.manager@example.pk";
  const OTHER_UID = "staff_other_888";
  const OTHER_EMAIL = "other.staff@example.pk";

  const ownerDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const staffDb = testEnv
    .authenticatedContext(STAFF_UID, {
      email: STAFF_EMAIL,
      email_verified: true,
    })
    .firestore();

  const created = new Date(Date.now() - 5000);

  // Bootstrapped owner creates primary owner doc + a STAFF admin doc
  await assertSucceeds(
    ownerDb.collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Primary Owner",
      role: "OWNER",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    ownerDb.collection("admins").doc(STAFF_UID).set({
      uid: STAFF_UID,
      email: STAFF_EMAIL,
      displayName: "Shop Manager",
      role: "STAFF",
      createdAt: created,
      updatedAt: created,
    })
  );

  // STAFF admin can operate on customer records and edit own displayName ONLY
  await assertSucceeds(staffDb.collection("customers").get());
  await assertSucceeds(
    staffDb.collection("admins").doc(STAFF_UID).update({
      displayName: "Branch Cashier",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // STAFF CANNOT self-escalate role to OWNER, add new admins, or delete admins
  await assertFails(
    staffDb.collection("admins").doc(STAFF_UID).update({
      role: "OWNER",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    staffDb.collection("admins").doc(OTHER_UID).set({
      uid: OTHER_UID,
      email: OTHER_EMAIL,
      displayName: "Unauthorized Co-Admin",
      role: "STAFF",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(staffDb.collection("admins").doc(ADMIN_UID).delete());

  // Primary Owner cannot be deleted or downgraded even by another OWNER; STAFF CAN be revoked by OWNER
  const SECONDARY_OWNER_UID = "owner_secondary_999";
  const SECONDARY_OWNER_EMAIL = "coowner@example.pk";
  await assertSucceeds(
    ownerDb.collection("admins").doc(SECONDARY_OWNER_UID).set({
      uid: SECONDARY_OWNER_UID,
      email: SECONDARY_OWNER_EMAIL,
      displayName: "Co-Owner",
      role: "OWNER",
      createdAt: created,
      updatedAt: created,
    })
  );
  const secondaryOwnerDb = testEnv
    .authenticatedContext(SECONDARY_OWNER_UID, {
      email: SECONDARY_OWNER_EMAIL,
      email_verified: true,
    })
    .firestore();

  await assertFails(
    secondaryOwnerDb.collection("admins").doc(ADMIN_UID).update({
      role: "STAFF",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    secondaryOwnerDb.collection("admins").doc(ADMIN_UID).update({
      email: "hijack@example.pk",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(ownerDb.collection("admins").doc(ADMIN_UID).delete());
  await assertSucceeds(ownerDb.collection("admins").doc(STAFF_UID).delete());
});

test("Cross-customer isolation denies reading/writing another customer's payments, KYC docs, DCA logs, notifications, and admin-only collections", async () => {
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const custADb = testEnv
    .authenticatedContext(CUSTOMER_A_UID, {
      email: CUSTOMER_A_EMAIL,
      email_verified: true,
    })
    .firestore();

  const ts = new Date(Date.now() - 4000);
  await adminDb.collection("customers").doc("cust_b").set(
    validCustomerPayload({
      customerCode: "SMF-2026-0002",
      fullName: "Bilal Khan",
      customerEmail: CUSTOMER_B_EMAIL,
      customerUid: CUSTOMER_B_UID,
      imei1: "354982110999888",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await adminDb.collection("customers").doc("cust_b").collection("documents").doc("CNIC_FRONT").set({
    customerUid: CUSTOMER_B_UID,
    customerEmail: CUSTOMER_B_EMAIL,
    docType: "CNIC_FRONT",
    base64Data: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJ",
    sizeBytes: 44,
    protectedRecord: true,
    createdAt: ts,
    updatedAt: ts,
  });
  await adminDb.collection("payments").doc("pay_b1").set({
    customerId: "cust_b",
    customerCode: "SMF-2026-0002",
    customerName: "Bilal Khan",
    customerUid: CUSTOMER_B_UID,
    customerEmail: CUSTOMER_B_EMAIL,
    amountPkr: 10000,
    paymentMethod: "CASH",
    referenceNumber: "CASH-1",
    receiptNumber: "RCPT-B1",
    installmentNumber: 1,
    verificationStatus: "VERIFIED",
    notes: "Payment",
    recordedByUid: ADMIN_UID,
    verifiedByUid: ADMIN_UID,
    paidAtEpochMs: Date.now() - 2000,
    createdAt: ts,
    updatedAt: ts,
  });
  await adminDb.collection("dca_logs").doc("dca_b1").set({
    customerId: "cust_b",
    customerCode: "SMF-2026-0002",
    customerUid: CUSTOMER_B_UID,
    customerEmail: CUSTOMER_B_EMAIL,
    imei1: "354982110999888",
    action: "DEVICE_LOCKED",
    provider: "ANDROID_DPC_LOCAL",
    status: "DISPATCHED",
    details: "Overdue lock",
    performedByUid: ADMIN_UID,
    createdAt: ts,
  });
  await adminDb.collection("notifications").doc("notif_b1").set({
    recipientRole: "CUSTOMER",
    customerId: "cust_b",
    customerUid: CUSTOMER_B_UID,
    customerEmail: CUSTOMER_B_EMAIL,
    category: "PAYMENT_REMINDER",
    title: "Reminder",
    message: "Installment due",
    readStatus: false,
    createdAt: ts,
    updatedAt: ts,
  });
  await adminDb.collection("dca_config").doc("default").set({
    selectedProvider: "ANDROID_DPC_LOCAL",
    baseUrl: "",
    webhookUrl: "",
    defaultGracePeriodDays: 3,
    autoLockAfterGraceDays: 7,
    updatedByUid: ADMIN_UID,
    createdAt: ts,
    updatedAt: ts,
  });

  // Customer A cannot access Customer B's documents, payments, DCA logs, or notifications
  await assertFails(custADb.collection("customers").doc("cust_b").collection("documents").doc("CNIC_FRONT").get());
  await assertFails(custADb.collection("payments").doc("pay_b1").get());
  await assertFails(custADb.collection("payments").where("customerUid", "==", CUSTOMER_B_UID).get());
  await assertFails(custADb.collection("dca_logs").doc("dca_b1").get());
  await assertFails(custADb.collection("notifications").doc("notif_b1").get());

  // Customer A cannot read admin-only collections (/admins list, /audit_logs, /dca_config)
  await assertFails(custADb.collection("admins").get());
  await assertFails(custADb.collection("audit_logs").get());
  await assertFails(custADb.collection("dca_config").doc("default").get());

  // Customer A cannot spoof non-dispute notifications to ADMIN
  await assertFails(
    custADb.collection("notifications").doc("notif_spoof_admin").set({
      recipientRole: "ADMIN",
      customerId: "cust_a",
      customerUid: CUSTOMER_A_UID,
      customerEmail: CUSTOMER_A_EMAIL,
      category: "DEVICE_UNLOCKED",
      title: "Fake Unlock",
      message: "Attempted fake system notification",
      readStatus: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

