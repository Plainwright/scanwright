package app.plainwright.scan.model

/** What the camera is for. */
enum class CameraMode {
    /** One photo, then straight on to its corners. */
    SINGLE,

    /** One page after another. */
    BATCH,

    /** The front and the back of a card, put on one page. */
    ID_CARD,

    /** Reads a QR code or barcode and shows what it says. Nothing is saved. */
    QR,
}
