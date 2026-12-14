import * as admin from "firebase-admin";
import { onDocumentCreated, onDocumentWritten } from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";

admin.initializeApp();
const db = admin.firestore();

const SYNCED_COLLECTIONS = new Set([
  "categories",
  "products",
  "productVariants",
  "barcodes",
  "customers",
  "suppliers",
  "sales",
  "returns",
  "stockMovements",
  "purchases",
  "supplierPayments",
  "customerLedger",
  "expenses",
  "shifts",
  "cashMovements",
  "settings",
  "auditLogs"
]);

function validateMinorAmounts(data: FirebaseFirestore.DocumentData): void {
  const minorFields = ["sellingPriceMinor", "costPriceMinor", "grandTotalMinor", "amountMinor", "totalMinor"];
  for (const field of minorFields) {
    if (field in data && typeof data[field] === "number" && data[field] < 0) {
      throw new Error(`Invalid negative monetary minor value in field ${field}`);
    }
  }
}

function formatDayKey(epochMillis: number): string {
  const d = new Date(epochMillis);
  const yy = String(d.getUTCFullYear()).slice(-2);
  const mm = String(d.getUTCMonth() + 1).padStart(2, "0");
  const dd = String(d.getUTCDate()).padStart(2, "0");
  return `${yy}${mm}${dd}`;
}

/**
 * Stamps authoritative serverUpdatedAt epoch milliseconds on synced documents and rejects
 * invalid negative money amounts.
 */
export const stampSyncedDocument = onDocumentWritten(
  "businesses/{businessId}/{collectionId}/{docId}",
  async (event) => {
    const { collectionId } = event.params;
    if (!SYNCED_COLLECTIONS.has(collectionId)) {
      return;
    }
    const after = event.data?.after;
    if (!after || !after.exists) {
      return;
    }
    const data = after.data();
    if (!data) {
      return;
    }
    validateMinorAmounts(data);

    const beforeData = event.data?.before?.data();
    const onlyServerTimestampChanged =
      beforeData !== undefined &&
      data.version === beforeData.version &&
      data.updatedAt === beforeData.updatedAt &&
      data.serverUpdatedAt !== beforeData.serverUpdatedAt;

    if (onlyServerTimestampChanged) {
      return;
    }

    const nowMillis = Date.now();
    await after.ref.set(
      {
        serverUpdatedAt: nowMillis,
        version: typeof data.version === "number" ? data.version : 1
      },
      { merge: true }
    );
  }
);

/**
 * Maintains multi-branch daily sales summaries whenever a completed offline/online sale arrives.
 */
export const aggregateDailyBranchSale = onDocumentCreated(
  "businesses/{businessId}/sales/{saleId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) {
      return;
    }
    const sale = snapshot.data();
    if (sale.status === "VOIDED") {
      return;
    }
    const { businessId } = event.params;
    const branchId = String(sale.branchId ?? "default");
    const createdAt = typeof sale.createdAt === "number" ? sale.createdAt : Date.now();
    const dayKey = formatDayKey(createdAt);
    const summaryRef = db.doc(`businesses/${businessId}/dailyBranchSummaries/${branchId}_${dayKey}`);

    const grandTotalMinor = Number(sale.grandTotalMinor ?? 0);
    const dueMinor = Number(sale.dueMinor ?? 0);
    const paidMinor = Math.max(0, grandTotalMinor - dueMinor);

    await db.runTransaction(async (tx) => {
      const existing = await tx.get(summaryRef);
      const cur = existing.data() ?? {};
      tx.set(
        summaryRef,
        {
          businessId,
          branchId,
          dayKey,
          totalSalesMinor: Number(cur.totalSalesMinor ?? 0) + grandTotalMinor,
          totalPaidMinor: Number(cur.totalPaidMinor ?? 0) + paidMinor,
          totalDueMinor: Number(cur.totalDueMinor ?? 0) + dueMinor,
          billCount: Number(cur.billCount ?? 0) + 1,
          updatedAt: Date.now()
        },
        { merge: true }
      );
    });
  }
);

/**
 * Assigns a monotonic per-business deviceCode (D01, D02, ...) for conflict-free offline invoice numbers.
 */
export const assignDeviceCode = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required");
  }
  const businessId = String(request.data?.businessId ?? "");
  const branchId = String(request.data?.branchId ?? "");
  const deviceId = String(request.data?.deviceId ?? "");
  const deviceName = String(request.data?.deviceName ?? "Android POS");

  if (!businessId || !branchId || !deviceId) {
    throw new HttpsError("invalid-argument", "businessId, branchId, and deviceId are required");
  }

  const callerDoc = await db.doc(`businesses/${businessId}/users/${request.auth.uid}`).get();
  const roleName = String(request.auth.token.role ?? callerDoc.data()?.roleName ?? "");
  if (roleName !== "OWNER" && roleName !== "MANAGER") {
    throw new HttpsError("permission-denied", "Only Owner or Manager can register devices");
  }

  const businessRef = db.doc(`businesses/${businessId}`);
  const deviceRef = db.doc(`businesses/${businessId}/devices/${deviceId}`);

  const deviceCode = await db.runTransaction(async (tx) => {
    const existingDevice = await tx.get(deviceRef);
    const existingCode = existingDevice.data()?.deviceCode;
    if (typeof existingCode === "string" && existingCode.length > 0) {
      return existingCode;
    }

    const businessSnap = await tx.get(businessRef);
    const nextSeq = Number(businessSnap.data()?.nextDeviceSeq ?? 0) + 1;
    const allocatedCode = `D${String(nextSeq).padStart(2, "0")}`;

    tx.set(businessRef, { nextDeviceSeq: nextSeq, updatedAt: Date.now() }, { merge: true });
    tx.set(
      deviceRef,
      {
        id: deviceId,
        businessId,
        branchId,
        deviceCode: allocatedCode,
        deviceName,
        registeredBy: request.auth!.uid,
        createdAt: Date.now(),
        updatedAt: Date.now()
      },
      { merge: true }
    );
    return allocatedCode;
  });

  return { deviceCode };
});
