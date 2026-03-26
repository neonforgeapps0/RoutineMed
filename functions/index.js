const admin = require("firebase-admin");
const {onDocumentCreated} = require("firebase-functions/v2/firestore");
const {logger} = require("firebase-functions");

admin.initializeApp();

exports.sendRoutineMedMessageNotification = onDocumentCreated(
  "messages/{conversationId}/items/{messageId}",
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) return;

    const message = snapshot.data();
    if (!message) return;

    const receiverId = message.receiverId;
    const senderId = message.senderId;
    if (!receiverId || !senderId || receiverId === senderId) return;

    const privateSnap = await admin.firestore()
      .collection("user_private")
      .doc(receiverId)
      .get();

    const token = privateSnap.get("fcmToken");
    if (!token) {
      logger.warn("No FCM token found for receiver", {receiverId});
      return;
    }

    const senderSnap = await admin.firestore()
      .collection("users")
      .doc(senderId)
      .get();

    const senderName = senderSnap.get("displayName") || "RoutineMed";
    const isUrgentAlert = message.isTemplate === true;
    const body = typeof message.text === "string" ? message.text : "";

    const payload = {
      token,
      notification: {
        title: isUrgentAlert ?
          "Caregiver needs your attention" :
          senderName,
        body: (isUrgentAlert ?
          `IMPORTANT: ${body || "Open RoutineMed to check this support alert."}` :
          body) || (
          "You have a new message."),
      },
      data: {
        senderId,
        senderName,
        body,
        messageId: message.messageId || snapshot.id,
        isUrgentAlert: String(isUrgentAlert),
        open_patient_messages: "true",
        open_caregiver_id: senderId,
      },
      android: {
        priority: "high",
        notification: {
          channelId: isUrgentAlert ?
            "routinemed_caregiver_alerts_v3" :
            "routinemed_messages_v2",
          clickAction: "com.routinemed.app.OPEN_PATIENT_MESSAGES",
          sound: "default",
          defaultVibrateTimings: true,
          priority: isUrgentAlert ? "max" : "high",
        },
      },
    };

    await admin.messaging().send(payload);
    logger.info("Sent push notification", {
      receiverId,
      senderId,
      isUrgentAlert,
      messageId: message.messageId || snapshot.id,
    });
  }
);
