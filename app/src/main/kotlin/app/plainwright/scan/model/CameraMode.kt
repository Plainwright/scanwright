package app.plainwright.scan.model

/** What the camera is for. */
enum class CameraMode {
    /** One photo, then straight on to its corners. */
    SINGLE,

    /** One page after another. */
    BATCH,

    /** An open book: each photo becomes two pages, split at the fold. One after another, as in [BATCH]. */
    BOOK,

    /** A whiteboard: the board turns white and the pens strong. */
    WHITEBOARD,

    /** The front and the back of a card, put on one page. */
    ID_CARD,

    /** Reads a QR code or barcode and shows what it says. Nothing is saved. */
    QR,
}
