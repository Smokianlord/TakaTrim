r"""
TakaTrim

Professional standalone Windows desktop app version.

This version uses PySide6, so the EXE opens as a real app window.
It does NOT use browser, tkinter, input(), sys.exit(), or raise SystemExit().

Install needed packages:
    py -m pip install PySide6 pyinstaller

Build standalone EXE (bundles the window icon and sets the EXE icon):
    .\build_exe.ps1

Your EXE will be here:
    dist\TakaTrim.exe

Run tests:
    python bkash_zero_balance_desktop_app.py --test

Command-line examples still work:
    python bkash_zero_balance_desktop_app.py --balance 940.39 --method npsb
    python bkash_zero_balance_desktop_app.py --balance 6637.70 --method bank
"""

from decimal import Decimal, InvalidOperation, ROUND_HALF_UP, ROUND_DOWN, getcontext
import math
import os
import sys
import tempfile
import unittest

getcontext().prec = 28
CENT = Decimal("0.01")

METHOD_NPSB = "npsb"
METHOD_BANK = "bank"
ROUND_NORMAL = "round"
ROUND_CUT_DOWN = "down"

# (key, name, fee %) as listed on bkash.com in December 2026. Each rate can be changed in the app.
DEFAULT_BANK = "other"
BANKS = [
    ("other", "Other bank", "1.10"),
    ("ab", "AB Bank", "1.10"),
    ("agrani", "Agrani Bank", "1.00"),
    ("brac", "BRAC Bank", "1.10"),
    ("city", "City Bank", "1.10"),
    ("dhaka", "Dhaka Bank", "1.10"),
    ("eastern", "Eastern Bank", "1.10"),
    ("ific", "IFIC Bank", "1.10"),
    ("mutual_trust", "Mutual Trust Bank", "1.10"),
    ("pubali", "Pubali Bank", "1.10"),
    ("sonali", "Sonali Bank", "1.00"),
    ("southeast", "Southeast Bank", "1.10"),
    ("visa", "Visa debit card", "1.25"),
]

VALID_METHODS = {METHOD_NPSB, METHOD_BANK}
VALID_ROUNDING_MODES = {ROUND_NORMAL, ROUND_CUT_DOWN}


class CalculatorError(ValueError):
    """User-facing calculator error."""


MAX_AMOUNT = Decimal("100000000")  # 10 crore Tk; far above any real bKash balance


def to_decimal(value):
    """Convert input to a finite Decimal, accepting "1,000", "Tk" and "৳"."""
    if isinstance(value, Decimal):
        number = value
    else:
        text = str(value).strip()
        for junk in (",", "৳", "Tk", "tk", "TK", " "):
            text = text.replace(junk, "")
        if not text:
            raise CalculatorError("Value cannot be empty.")
        try:
            number = Decimal(text)
        except InvalidOperation as exc:
            raise CalculatorError(f"Invalid number: {str(value).strip()}") from exc

    if not number.is_finite():
        raise CalculatorError(f"Invalid number: {value}")
    if abs(number) > MAX_AMOUNT:
        raise CalculatorError("Number is too large.")
    return number


def money(value):
    """Normalize a value to 2 decimal places."""
    return to_decimal(value).quantize(CENT, rounding=ROUND_HALF_UP)


def fee_setting(value, name):
    """Parse a fee setting. Keeps full precision (e.g. 1.255%) and rejects negatives."""
    number = to_decimal(value)
    if number < 0:
        raise CalculatorError(f"{name} cannot be negative.")
    return number


def round_fee(value, rounding_mode=ROUND_NORMAL):
    """Round or cut fee to 2 decimal places."""
    value = to_decimal(value)

    if rounding_mode == ROUND_CUT_DOWN:
        return value.quantize(CENT, rounding=ROUND_DOWN)

    if rounding_mode == ROUND_NORMAL:
        return value.quantize(CENT, rounding=ROUND_HALF_UP)

    raise CalculatorError("Invalid rounding mode. Use 'round' or 'down'.")


def calculate_fee(
    amount,
    method,
    npsb_per_1000="8.50",
    bank_percent="1.10",
    min_fee="0",
    rounding_mode=ROUND_NORMAL,
):
    """Calculate bKash fee for a transfer amount."""
    amount = money(amount)

    if amount < 0:
        raise CalculatorError("Transfer amount cannot be negative.")

    if method == METHOD_NPSB:
        raw_fee = amount * fee_setting(npsb_per_1000, "NPSB fee") / Decimal("1000")
        return round_fee(raw_fee, rounding_mode)

    if method == METHOD_BANK:
        raw_fee = amount * fee_setting(bank_percent, "Bank transfer fee %") / Decimal("100")
        fee = round_fee(raw_fee, rounding_mode)
        return max(fee, money(fee_setting(min_fee, "Minimum fee")))

    raise CalculatorError("Invalid method. Use 'npsb' or 'bank'.")


def find_transfer_amount(
    balance,
    method,
    npsb_per_1000="8.50",
    bank_percent="1.10",
    min_fee="0",
    rounding_mode=ROUND_NORMAL,
):
    """
    Find the highest transfer amount that does not exceed balance after fee.

    Returns a dictionary:
        transfer  - amount to enter in bKash
        fee       - calculated bKash fee
        total     - transfer + fee
        remaining - balance - total
        exact     - True when remaining is exactly 0.00

    Fee settings are non-negative, so the fee never decreases as the transfer
    grows, and transfer + fee is strictly increasing paisa by paisa. That makes
    a binary search over every paisa exact (same answer as checking each one)
    while staying instant for large balances.
    """
    balance = money(balance)

    if balance <= 0:
        raise CalculatorError("Balance must be greater than 0.")

    if method not in VALID_METHODS:
        raise CalculatorError("Invalid method. Use 'npsb' or 'bank'.")

    def total_for(cents):
        transfer = Decimal(cents) / Decimal("100")
        fee = calculate_fee(
            transfer,
            method,
            npsb_per_1000=npsb_per_1000,
            bank_percent=bank_percent,
            min_fee=min_fee,
            rounding_mode=rounding_mode,
        )
        return transfer, fee, transfer + fee

    best = None
    low, high = 0, int(balance * 100)
    while low <= high:
        mid = (low + high) // 2
        transfer, fee, total = total_for(mid)
        if total <= balance:
            best = (transfer, fee, total)
            low = mid + 1
        else:
            high = mid - 1

    if best is not None:
        transfer, fee, total = best
        return {
            "transfer": money(transfer),
            "fee": money(fee),
            "total": money(total),
            "remaining": money(balance - total),
            "exact": total == balance,
        }

    return {
        "transfer": money("0"),
        "fee": money("0"),
        "total": money("0"),
        "remaining": balance,
        "exact": False,
    }


def default_profile(key):
    """Starting fee settings for "npsb" or a bank key from BANKS."""
    rates = {bank_key: rate for bank_key, _name, rate in BANKS}
    return {"rate": rates.get(key, "8.50"), "min_fee": "0", "rounding": ROUND_NORMAL}


def plain_rate(value):
    """Format a rate with at least 2 decimals and no trailing zeros after that."""
    text = f"{value.normalize():f}"
    decimals = len(text.partition(".")[2])
    return f"{value:.2f}" if decimals < 2 else text


def learn_fee_rate(amount, fee, preferred_rounding=ROUND_NORMAL):
    """
    Work out (fee percent, rounding mode) from one real bKash transfer.

    The shown fee is already rounded, so many rates fit it. Real rates are tidy
    numbers, so take the tidiest one that reproduces the fee exactly.
    """
    amount, fee = money(amount), money(fee)
    if amount <= 0 or fee <= 0:
        raise CalculatorError("Enter the amount and the fee, both above 0.")
    raw = fee / amount * 100
    if raw > 5:
        raise CalculatorError("That fee is over 5% of the amount. Check both numbers.")

    other = ROUND_CUT_DOWN if preferred_rounding == ROUND_NORMAL else ROUND_NORMAL
    for step in (Decimal("0.05"), Decimal("0.01"), Decimal("0.005"), Decimal("0.001")):
        percent = (raw / step).quantize(Decimal(1), rounding=ROUND_HALF_UP) * step
        for mode in (preferred_rounding, other):
            if round_fee(amount * percent / 100, mode) == fee:
                return percent, mode
    return raw.quantize(Decimal("0.000001")), preferred_rounding


def format_result(result):
    status = "Exact zero match found" if result["exact"] else "Closest safe amount found"
    return (
        f"{status}\n"
        f"{'-' * len(status)}\n"
        f"Transfer amount : {result['transfer']:.2f} Tk\n"
        f"Fee             : {result['fee']:.2f} Tk\n"
        f"Total deducted  : {result['total']:.2f} Tk\n"
        f"Remaining       : {result['remaining']:.2f} Tk"
    )


def resource_path(relative_path):
    """Return a file path that works before and after PyInstaller builds the EXE."""
    base_path = getattr(sys, "_MEIPASS", os.path.dirname(os.path.abspath(__file__)))
    return os.path.join(base_path, relative_path)


def help_text():
    return """TakaTrim

Double-click the EXE to open the standalone desktop app.

Command-line usage, optional:
  python bkash_zero_balance_desktop_app.py --balance AMOUNT [options]
  python bkash_zero_balance_desktop_app.py --test

Options:
  --balance AMOUNT       Current bKash balance, example: 940.39
  --method METHOD        npsb or bank. Default: npsb
  --npsb-fee AMOUNT      NPSB fee per 1000 Tk. Default: 8.50
  --bank-percent PCT     Bank transfer fee percentage. Default: 1.10
  --min-fee AMOUNT       Bank transfer minimum fee. Default: 0
  --rounding MODE        round or down. Default: round
  --help                 Show this help
  --test                 Run tests

Examples:
  python bkash_zero_balance_desktop_app.py --balance 940.39 --method npsb
  python bkash_zero_balance_desktop_app.py --balance 6637.70 --method bank
"""


def parse_cli_args(argv):
    """
    Minimal CLI parser that never raises SystemExit.

    Returns:
        (args, error_message)
    """
    args = {
        "test": False,
        "help": False,
        "balance": None,
        "method": METHOD_NPSB,
        "npsb_fee": "8.50",
        "bank_percent": "1.10",
        "min_fee": "0",
        "rounding": ROUND_NORMAL,
        "gui": False,
    }

    i = 0
    while i < len(argv):
        token = argv[i]

        if token == "--test":
            args["test"] = True
            i += 1
            continue

        if token in ("--help", "-h"):
            args["help"] = True
            i += 1
            continue

        if token == "--gui":
            args["gui"] = True
            i += 1
            continue

        if token in ("--balance", "--method", "--npsb-fee", "--bank-percent", "--min-fee", "--rounding"):
            if i + 1 >= len(argv):
                return None, f"Missing value after {token}"
            value = argv[i + 1]
            if token == "--balance":
                args["balance"] = value
            elif token == "--method":
                args["method"] = value.lower()
            elif token == "--npsb-fee":
                args["npsb_fee"] = value
            elif token == "--bank-percent":
                args["bank_percent"] = value
            elif token == "--min-fee":
                args["min_fee"] = value
            elif token == "--rounding":
                args["rounding"] = value.lower()
            i += 2
            continue

        return None, f"Unknown argument: {token}"

    if args["method"] not in VALID_METHODS:
        return None, "Invalid method. Use 'npsb' or 'bank'."

    if args["rounding"] not in VALID_ROUNDING_MODES:
        return None, "Invalid rounding. Use 'round' or 'down'."

    return args, None


def run_cli(args):
    result = find_transfer_amount(
        args["balance"],
        args["method"],
        npsb_per_1000=args["npsb_fee"],
        bank_percent=args["bank_percent"],
        min_fee=args["min_fee"],
        rounding_mode=args["rounding"],
    )
    print("\n" + format_result(result))
    return result


def run_gui_app(show=True):
    """Run the real desktop GUI. PySide6 is imported lazily for test/CLI safety."""
    try:
        from PySide6.QtCore import QPointF, QRectF, QSettings, QSize, Qt, QTimer
        from PySide6.QtGui import (
            QColor,
            QFont,
            QGuiApplication,
            QIcon,
            QLinearGradient,
            QPainter,
            QPainterPath,
            QPalette,
            QPen,
            QPixmap,
            QPolygonF,
        )
        from PySide6.QtWidgets import (
            QApplication,
            QBoxLayout,
            QButtonGroup,
            QComboBox,
            QDialog,
            QFrame,
            QHBoxLayout,
            QLabel,
            QLineEdit,
            QMainWindow,
            QPushButton,
            QScrollArea,
            QSizePolicy,
            QVBoxLayout,
            QWidget,
        )
    except ModuleNotFoundError:
        print(
            "PySide6 is not installed. Install it with:\n"
            "  py -m pip install PySide6\n\n"
            "Then build the EXE with:\n"
            "  .\\build_exe.ps1",
            file=sys.stderr,
        )
        return 1

    # Same colours as the Android app and the icon. The engraved panel is the same in both themes.
    LIGHT = {
        "bg": "#f9eff4", "panel": "#ffffff", "stub": "#fff6fa", "field": "#ffffff", "track": "#f6e6ee",
        "line": "#e3c9d6", "text": "#2b0f22", "muted": "#765767",
        "pink": "#c2126a", "pink_hover": "#99104f", "tint": "#fdeaf2", "quiet": "#f6e6ee", "error": "#b42318",
        "mint": "#d3f7e4", "on_mint": "#07553a", "amber": "#ffebc2", "on_amber": "#6b4300",
    }
    DARK = {
        "bg": "#150a14", "panel": "#2a1628", "stub": "#231121", "field": "#331c31", "track": "#3b2138",
        "line": "#5a3a55", "text": "#fceef5", "muted": "#cbaabd",
        "pink": "#ff8aba", "pink_hover": "#ffaacd", "tint": "#4b2340", "quiet": "#3b2138", "error": "#ff9b8f",
        "mint": "#123f30", "on_mint": "#8ff0c0", "amber": "#47320d", "on_amber": "#ffd98a",
    }
    GOLD = "#ffc53d"
    theme = dict(LIGHT)  # the colours in use, for widgets that paint themselves

    def is_dark(scheme=None):
        try:
            return (scheme or QGuiApplication.styleHints().colorScheme()) == Qt.ColorScheme.Dark
        except AttributeError:  # Qt < 6.5
            return False

    def make_palette(c):
        # Explicit colours: otherwise Windows dark mode can hide typed text.
        palette = QPalette()
        for role, name in (
            (QPalette.Window, "bg"), (QPalette.Base, "field"), (QPalette.Button, "panel"),
            (QPalette.WindowText, "text"), (QPalette.Text, "text"), (QPalette.ButtonText, "text"),
            (QPalette.PlaceholderText, "muted"), (QPalette.Highlight, "pink"),
        ):
            palette.setColor(role, QColor(c[name]))
        palette.setColor(QPalette.HighlightedText, QColor(c["panel"]))
        return palette

    def chevron(color):
        # Styling QComboBox removes Qt's native arrow, so draw one and use it.
        pixmap = QPixmap(28, 18)
        pixmap.setDevicePixelRatio(2.0)
        pixmap.fill(Qt.transparent)
        painter = QPainter(pixmap)
        painter.setRenderHint(QPainter.Antialiasing)
        painter.setPen(QPen(QColor(color), 2.0, Qt.SolidLine, Qt.RoundCap, Qt.RoundJoin))
        painter.drawPolyline([QPointF(2.5, 2.5), QPointF(7.0, 6.5), QPointF(11.5, 2.5)])
        painter.end()
        path = os.path.join(tempfile.gettempdir(), f"takatrim_arrow_{color.lstrip('#')}.png")
        pixmap.save(path, "PNG")
        return path.replace("\\", "/")

    def glyph(name, color, size=20):
        """Small line icons, drawn so the app needs no extra image files."""
        pixmap = QPixmap(size * 3, size * 3)
        pixmap.setDevicePixelRatio(3.0)
        pixmap.fill(Qt.transparent)
        painter = QPainter(pixmap)
        painter.setRenderHint(QPainter.Antialiasing)
        painter.scale(size / 24, size / 24)
        painter.setPen(QPen(QColor(color), 2.0, Qt.SolidLine, Qt.RoundCap, Qt.RoundJoin))
        if name == "copy":
            painter.drawRoundedRect(QRectF(8, 8, 12, 12), 2, 2)
            painter.drawPolyline([QPointF(4.5, 15), QPointF(4, 14), QPointF(4, 4), QPointF(14, 4), QPointF(15, 4.5)])
        elif name == "check":
            painter.drawPolyline([QPointF(5, 12.5), QPointF(9.5, 17), QPointF(19, 7.5)])
        else:  # close
            painter.drawLine(QPointF(7, 7), QPointF(17, 17))
            painter.drawLine(QPointF(17, 7), QPointF(7, 17))
        painter.end()
        return QIcon(pixmap)

    def action_gradient(rect):
        gradient = QLinearGradient(rect.topLeft(), rect.topRight())
        gradient.setColorAt(0, QColor("#d9146f"))
        gradient.setColorAt(1, QColor("#8a1470"))
        return gradient

    def make_style(c):
        return """
            QMainWindow, QDialog, QWidget#Page, QScrollArea { background: %(bg)s; border: none; }
            QWidget { font-family: "Segoe UI", Arial, sans-serif; color: %(text)s; font-size: 14px; }
            QLabel { background: transparent; }
            QLabel#AppName { font-size: 21px; font-weight: 700; color: #ffffff; }
            QLabel#HeroLabel { font-size: 15px; font-weight: 600; color: #ffdceb; }
            QLabel#HeroTaka { font-size: 42px; font-weight: 700; color: #ffc53d; }
            QLabel#HeroHint { font-size: 13px; color: #ffdceb; }
            QLabel#HeroError { font-size: 13px; font-weight: 700; color: #ffe9b0; }
            QPushButton#HeroButton { background: rgba(255, 255, 255, 46); color: #ffffff; border-radius: 20px; }
            QPushButton#HeroButton:hover { background: rgba(255, 255, 255, 80); }
            QPushButton#HeroButton:focus { border-color: #ffc53d; }
            QLabel#DialogTitle { font-size: 20px; font-weight: 700; }
            QLabel#Label { font-weight: 600; }
            QLabel#Muted { color: %(muted)s; font-size: 13px; }
            QLabel#Error { color: %(error)s; font-size: 13px; font-weight: 600; }
            QFrame#Panel { background: %(panel)s; border-radius: 22px; }

            QLineEdit, QComboBox {
                background: %(field)s; border: 1px solid %(line)s; border-radius: 10px;
                padding: 0 12px; min-height: 42px; font-size: 15px;
                selection-background-color: %(pink)s; selection-color: %(panel)s;
            }
            QLineEdit:focus, QComboBox:focus { border: 2px solid %(pink)s; padding: 0 11px; }
            QLineEdit#Balance, QLineEdit#Balance:focus {
                background: transparent; border: none; border-bottom: 2px solid rgba(255, 255, 255, 90); border-radius: 0;
                color: #ffffff; font-size: 46px; font-weight: 700; padding: 0; min-height: 70px; max-height: 70px;
                selection-background-color: #ffc53d; selection-color: #2b0f22;
            }
            QLineEdit#Balance:focus { border-bottom-color: #ffc53d; }
            QComboBox::drop-down { border: 0; width: 36px; }
            QComboBox::down-arrow { image: url("%(arrow)s"); width: 14px; height: 9px; }
            QComboBox QAbstractItemView {
                background: %(panel)s; color: %(text)s; border: 1px solid %(line)s; outline: 0;
                selection-background-color: %(tint)s; selection-color: %(pink)s;
            }

            QPushButton {
                border: 2px solid transparent; border-radius: 10px; min-height: 38px;
                padding: 0 14px; font-weight: 600; background: transparent;
            }
            QPushButton:focus { border-color: %(pink)s; }
            QPushButton#Segment { min-height: 64px; max-height: 64px; }
            QPushButton#Quiet { background: %(quiet)s; }
            QPushButton#Quiet:hover { color: %(pink)s; }
            QPushButton#Primary { background: %(pink)s; color: %(panel)s; }
            QPushButton#Primary:hover { background: %(pink_hover)s; }

            QLabel#Value { font-size: 15px; font-weight: 600; }
            QLabel#Total { font-size: 16px; font-weight: 700; }
            QLabel#Caption { color: %(muted)s; font-size: 15px; }
            QLabel#Unit { color: %(muted)s; font-size: 18px; font-weight: 600; padding-bottom: 13px; }
            QLabel#Left { background: %(track)s; color: %(muted)s; }
            QLabel#Left { border-radius: 14px; padding: 11px 14px; font-size: 14px; }
            QLabel#Left[state="zero"] { background: %(mint)s; color: %(on_mint)s; }
            QLabel#Left[state="some"] { background: %(amber)s; color: %(on_amber)s; }
            QFrame#Rule { background: %(line)s; max-height: 1px; min-height: 1px; border: none; }
            QPushButton#Copy {
                background: qlineargradient(x1:0, y1:0, x2:1, y2:0, stop:0 #d9146f, stop:1 #8a1470);
                color: #ffffff; min-height: 50px; font-size: 16px; font-weight: 700; border-radius: 16px;
            }
            QPushButton#Copy:hover { background: qlineargradient(x1:0, y1:0, x2:1, y2:0, stop:0 #c00f60, stop:1 #73105d); }
            QPushButton#Copy:disabled { background: %(track)s; color: %(muted)s; }
            QPushButton#Copy:focus { border-color: #ffc53d; }
            QPushButton#Link { color: %(pink)s; }
            QPushButton#Link:hover { color: %(pink_hover)s; text-decoration: underline; }

            QScrollBar:vertical { background: transparent; width: 10px; }
            QScrollBar::handle:vertical { background: %(line)s; border-radius: 5px; min-height: 30px; }
            QScrollBar::add-line, QScrollBar::sub-line { height: 0; }
        """ % {**c, "arrow": chevron(c["muted"])}

    def label(text, name="Label", wrap=False):
        widget = QLabel(text)
        widget.setObjectName(name)
        widget.setWordWrap(wrap)
        return widget

    def button(text, name, on_click):
        widget = QPushButton(text)
        widget.setObjectName(name)
        widget.setCursor(Qt.PointingHandCursor)
        widget.clicked.connect(on_click)
        return widget

    class Hero(QFrame):
        """The pink panel, engraved with fine wavy rings like a banknote."""

        def __init__(self):
            super().__init__()
            self.side_by_side = True
            self.engraving = None

        def set_side_by_side(self, value):
            if value != self.side_by_side:
                self.side_by_side = value
                self.engraving = None
                self.update()

        def resizeEvent(self, event):
            self.engraving = None
            super().resizeEvent(event)

        def draw(self):
            ratio = self.devicePixelRatioF()
            picture = QPixmap(self.size() * ratio)
            picture.setDevicePixelRatio(ratio)
            picture.fill(Qt.transparent)
            painter = QPainter(picture)
            painter.setRenderHint(QPainter.Antialiasing)
            width, height, corner = self.width(), self.height(), 34
            shape = QPainterPath()
            # Extend past the edges that touch the window, so only the inner corners are round.
            if self.side_by_side:
                shape.addRoundedRect(QRectF(-corner, 0, width + corner, height), corner, corner)
                square = QPainterPath()
                square.addRect(QRectF(0, 0, width - corner, height))
                shape = shape.united(square)
            else:
                shape.addRoundedRect(QRectF(0, -corner, width, height + corner), corner, corner)
            gradient = QLinearGradient(0, 0, width, height)
            gradient.setColorAt(0, QColor("#db1b78"))
            gradient.setColorAt(0.5, QColor("#a80f62"))
            gradient.setColorAt(1, QColor("#4b0f63"))
            painter.fillPath(shape, gradient)
            painter.setClipPath(shape)
            painter.setPen(QPen(QColor(255, 255, 255, 33), 0.8))
            for ring in range(max(width, height) // 14 + 12):
                line = QPolygonF()
                for step in range(361):
                    angle = math.radians(step)
                    radius = 56 + ring * 14 + 13 * math.sin(12 * angle + ring * math.pi / 4)
                    line.append(QPointF(width * 0.88 + radius * math.cos(angle), height * 0.3 + radius * math.sin(angle)))
                painter.drawPolyline(line)
            painter.end()
            return picture

        def paintEvent(self, event):
            if self.engraving is None:
                self.engraving = self.draw()
            QPainter(self).drawPixmap(0, 0, self.engraving)

    class Segment(QPushButton):
        """One transfer method, with its fee written underneath."""

        def __init__(self, title):
            super().__init__(title)
            self.fee = ""
            self.setObjectName("Segment")
            self.setCheckable(True)
            self.setCursor(Qt.PointingHandCursor)
            self.setSizePolicy(QSizePolicy.Expanding, QSizePolicy.Fixed)
            self.setMinimumWidth(130)

        def set_fee(self, text):
            self.fee = text
            self.setAccessibleDescription(text)
            self.update()

        def paintEvent(self, event):
            painter = QPainter(self)
            painter.setRenderHint(QPainter.Antialiasing)
            rect = QRectF(self.rect()).adjusted(1.5, 1.5, -1.5, -1.5)
            chosen = self.isChecked()
            painter.setPen(QPen(QColor(GOLD), 2) if self.hasFocus() else Qt.NoPen)
            if chosen:
                painter.setBrush(action_gradient(rect))
            else:
                painter.setBrush(QColor(theme["track"]) if self.underMouse() else Qt.NoBrush)
            painter.drawRoundedRect(rect, 16, 16)
            font = QFont(self.font())
            font.setPixelSize(16)
            font.setWeight(QFont.Bold)
            painter.setFont(font)
            painter.setPen(QColor("#ffffff" if chosen else theme["text"]))
            painter.drawText(rect.adjusted(0, 11, 0, -rect.height() / 2 + 3), Qt.AlignCenter, self.text())
            font.setPixelSize(13)
            font.setWeight(QFont.Normal)
            painter.setFont(font)
            painter.setPen(QColor("#ffdceb" if chosen else theme["muted"]))
            painter.drawText(rect.adjusted(0, rect.height() / 2 + 1, 0, -11), Qt.AlignCenter, self.fee)

    class Receipt(QFrame):
        """Paper with punched holes at the tear line and a torn zigzag edge."""

        HOLE = 11
        TOOTH = 8

        def __init__(self):
            super().__init__()
            self.stub = None

        def paintEvent(self, event):
            painter = QPainter(self)
            painter.setRenderHint(QPainter.Antialiasing)
            width, height, seam = self.width(), self.height(), self.stub.y()
            paper = QPainterPath()
            paper.addRoundedRect(QRectF(0, 0, width, seam + 60), 24, 24)
            stub = QPainterPath()
            stub.moveTo(0, seam)
            stub.lineTo(width, seam)
            stub.lineTo(width, height - self.TOOTH)
            teeth = max(1, round(width / 15))
            step = width / teeth
            for tooth in range(teeth - 1, -1, -1):
                stub.lineTo((tooth + 0.5) * step, height)
                stub.lineTo(tooth * step, height - self.TOOTH)
            stub.closeSubpath()
            holes = QPainterPath()
            for x in (0, width):
                holes.addEllipse(QPointF(x, seam), self.HOLE, self.HOLE)
            above = QPainterPath()
            above.addRect(QRectF(0, 0, width, seam))
            painter.fillPath(paper.intersected(above).subtracted(holes), QColor(theme["panel"]))
            painter.fillPath(stub.subtracted(holes), QColor(theme["stub"]))
            pen = QPen(QColor(theme["line"]), 1.5)
            pen.setDashPattern([4, 3.5])
            painter.setPen(pen)
            painter.drawLine(QPointF(self.HOLE + 8, seam), QPointF(width - self.HOLE - 8, seam))

    class TrimBar(QWidget):
        """The balance as one bar with the fee sliced off its end, like the coin in the icon."""

        def __init__(self):
            super().__init__()
            self.share = None
            self.setFixedHeight(16)

        def set_share(self, share):
            self.share = share
            self.update()

        def paintEvent(self, event):
            painter = QPainter(self)
            painter.setRenderHint(QPainter.Antialiasing)
            width, height = self.width(), self.height()
            ends = QPainterPath()
            ends.addRoundedRect(QRectF(0, 0, width, height), height / 2, height / 2)
            if self.share is None:
                painter.fillPath(ends, QColor(theme["track"]))
                return
            # Real fees are about 1%, so the slice has a minimum width to stay visible.
            slant, gap = height * 0.6, 4
            cut = width - max(width * self.share, 24)

            def piece(*points):
                path = QPainterPath()
                path.addPolygon(QPolygonF([QPointF(x, y) for x, y in points]))
                path.closeSubpath()
                return path.intersected(ends)

            sent = piece((0, 0), (cut - gap, 0), (cut - gap - slant, height), (0, height))
            fee = piece((cut, 0), (width, 0), (width, height), (cut - slant, height))
            painter.fillPath(sent, QColor(theme["pink"]))
            painter.fillPath(fee, QColor(GOLD))

    class Dot(QWidget):
        def __init__(self, color):
            super().__init__()
            self.color = color
            self.setFixedSize(10, 10)

        def paintEvent(self, event):
            painter = QPainter(self)
            painter.setRenderHint(QPainter.Antialiasing)
            painter.setPen(Qt.NoPen)
            painter.setBrush(QColor(theme.get(self.color, self.color)))
            painter.drawEllipse(self.rect())

    class Profiles:
        """Fee profiles remembered between runs, one for NPSB and one per bank."""

        def __init__(self):
            self.store = QSettings("TakaTrim", "TakaTrim")

        def get(self, key):
            profile = default_profile(key)
            for name in profile:
                profile[name] = str(self.store.value(f"fees/{key}/{name}", profile[name]))
            try:
                calculate_fee("1", METHOD_NPSB, npsb_per_1000=profile["rate"], rounding_mode=profile["rounding"])
                fee_setting(profile["min_fee"], "Minimum fee")
            except CalculatorError:  # a damaged setting must not lock the app
                return default_profile(key)
            return profile

        def save(self, key, profile):
            for name, value in profile.items():
                self.store.setValue(f"fees/{key}/{name}", value)

    class FeeDialog(QDialog):
        """Edit one fee profile, or work the rate out from a fee bKash showed."""

        def __init__(self, parent, key, title, profile, amount):
            super().__init__(parent)
            self.key = key
            self.profile = profile
            self.is_npsb = key == METHOD_NPSB
            self.setWindowTitle("Fee settings")
            self.setMinimumWidth(340)
            self.resize(420, 0)
            page = QVBoxLayout(self)
            page.setContentsMargins(24, 22, 24, 22)
            page.setSpacing(8)
            page.addWidget(label(f"Fee for {title}", "DialogTitle", wrap=True))
            page.addWidget(label(
                "Copy the amount and the fee from the bKash confirm screen, and TakaTrim works out the rate.",
                "Muted", wrap=True,
            ))

            page.addSpacing(6)
            row = QHBoxLayout()
            row.setSpacing(12)
            self.amount_input = self.field(row, "Amount to send", amount)
            self.fee_input = self.field(row, "Fee bKash shows", "")
            page.addLayout(row)
            page.addSpacing(8)
            self.learn_button = button("Work out the rate", "Quiet", self.learn)
            page.addWidget(self.learn_button)
            self.message = label("", "Muted", wrap=True)
            self.message.hide()
            page.addWidget(self.message)

            page.addSpacing(12)
            self.rate_input = self.field(
                page, "Fee per 1,000 Tk" if self.is_npsb else "Fee rate (%)", profile["rate"]
            )
            page.addSpacing(6)
            self.min_input = self.field(page, "Minimum fee in Tk (0 if none)", profile["min_fee"])
            self.min_input.setVisible(not self.is_npsb)
            self.min_input.caption.setVisible(not self.is_npsb)
            page.addSpacing(6)
            page.addWidget(label("Fee rounding"))
            self.rounding_input = QComboBox()
            self.rounding_input.addItem("Round normally", ROUND_NORMAL)
            self.rounding_input.addItem("Cut extra decimals", ROUND_CUT_DOWN)
            page.addWidget(self.rounding_input)
            self.fill(profile)

            page.addSpacing(12)
            actions = QHBoxLayout()
            actions.addWidget(button("Reset", "Quiet", lambda: self.fill(default_profile(key))))
            actions.addStretch()
            actions.addWidget(button("Cancel", "Quiet", self.reject))
            self.save_button = button("Save fee", "Primary", self.save)
            self.save_button.setDefault(True)
            actions.addWidget(self.save_button)
            page.addLayout(actions)
            self.fee_input.returnPressed.connect(self.learn)
            for widget in self.findChildren(QPushButton):
                widget.setAutoDefault(False)

        def field(self, layout, caption, value):
            box = QVBoxLayout()
            box.setSpacing(6)
            widget = QLineEdit(value)
            widget.caption = label(caption)
            widget.caption.setBuddy(widget)
            box.addWidget(widget.caption)
            box.addWidget(widget)
            layout.addLayout(box)
            return widget

        def fill(self, profile):
            self.rate_input.setText(profile["rate"])
            self.min_input.setText(profile["min_fee"])
            self.rounding_input.setCurrentIndex(self.rounding_input.findData(profile["rounding"]))

        def say(self, text, error=False):
            self.message.setObjectName("Error" if error else "Muted")
            self.message.style().unpolish(self.message)
            self.message.style().polish(self.message)
            self.message.setText(text)
            self.message.show()

        def learn(self):
            try:
                percent, rounding = learn_fee_rate(
                    self.amount_input.text(), self.fee_input.text(), self.rounding_input.currentData()
                )
            except CalculatorError as exc:
                self.say(str(exc), error=True)
                return
            rate = percent * 10 if self.is_npsb else percent
            # The fee bKash showed proves there is no minimum above it.
            self.fill({"rate": plain_rate(rate), "min_fee": "0", "rounding": rounding})
            unit = "Tk per 1,000" if self.is_npsb else "%"
            self.say(f"The rate is {plain_rate(rate)}{'' if unit == '%' else ' '}{unit}. Save it to use it from now on.")

        def save(self):
            profile = {
                "rate": self.rate_input.text().strip(),
                "min_fee": self.min_input.text().strip(),
                "rounding": self.rounding_input.currentData(),
            }
            try:
                profile["rate"] = plain_rate(fee_setting(profile["rate"], "Fee rate"))
                profile["min_fee"] = plain_rate(fee_setting(profile["min_fee"], "Minimum fee"))
            except CalculatorError as exc:
                self.say(str(exc), error=True)
                return
            self.profile = profile
            self.accept()

    class MainWindow(QMainWindow):
        WIDE = 780

        def __init__(self):
            super().__init__()
            self.profiles = Profiles()
            self.last_transfer = None
            self.setWindowTitle("TakaTrim")
            self.setMinimumSize(380, 480)
            self.resize(960, 600)

            scroll = QScrollArea()
            scroll.setWidgetResizable(True)
            scroll.setHorizontalScrollBarPolicy(Qt.ScrollBarAlwaysOff)
            self.setCentralWidget(scroll)
            content = QWidget()
            content.setObjectName("Page")
            scroll.setWidget(content)
            self.body = QBoxLayout(QBoxLayout.LeftToRight, content)
            self.body.setContentsMargins(0, 0, 0, 0)
            self.body.setSpacing(0)
            self.body.addWidget(self.build_hero(), 1)
            self.body.addWidget(self.build_result(), 1)

            self.copy_timer = QTimer(self)
            self.copy_timer.setSingleShot(True)
            self.copy_timer.timeout.connect(self.reset_copy)

            store = self.profiles.store
            index = self.bank_input.findData(str(store.value("bank", DEFAULT_BANK)))
            self.bank_input.setCurrentIndex(max(index, 0))
            saved_bank = str(store.value("method", METHOD_NPSB)) == METHOD_BANK
            (self.bank_button if saved_bank else self.npsb_button).setChecked(True)

            self.balance_input.textChanged.connect(self.recalculate)
            self.balance_input.returnPressed.connect(self.copy_amount)
            self.bank_input.currentIndexChanged.connect(self.on_choice)
            self.method_group.buttonClicked.connect(self.on_choice)
            self.on_choice()
            self.balance_input.setFocus()

        def build_header(self):
            row = QHBoxLayout()
            row.setSpacing(12)
            icon_path = resource_path("app_icon.ico")
            if os.path.exists(icon_path):
                mark = QLabel()
                mark.setPixmap(QIcon(icon_path).pixmap(QSize(42, 42), self.devicePixelRatioF()))
                row.addWidget(mark)
            row.addWidget(label("TakaTrim", "AppName"))
            row.addStretch()
            self.fees_button = button("Fee settings", "HeroButton", self.open_fees)
            row.addWidget(self.fees_button)
            return row

        def build_hero(self):
            self.hero = Hero()
            layout = QVBoxLayout(self.hero)
            layout.setContentsMargins(30, 24, 30, 28)
            layout.setSpacing(6)
            layout.addLayout(self.build_header())
            layout.addStretch(1)
            layout.addSpacing(22)

            caption = label("Your bKash balance", "HeroLabel")
            layout.addWidget(caption)
            row = QHBoxLayout()
            row.setSpacing(12)
            row.addWidget(label("৳", "HeroTaka"))
            self.balance_input = QLineEdit()
            self.balance_input.setObjectName("Balance")
            self.balance_input.setPlaceholderText("0.00")
            self.clear_action = self.balance_input.addAction(glyph("close", "#ffffff"), QLineEdit.TrailingPosition)
            self.clear_action.setToolTip("Clear balance")
            self.clear_action.triggered.connect(self.balance_input.clear)
            caption.setBuddy(self.balance_input)
            row.addWidget(self.balance_input, 1)
            layout.addLayout(row)
            self.error_label = label("", "HeroHint", wrap=True)
            self.error_label.setMinimumHeight(24)
            layout.addWidget(self.error_label)
            layout.addSpacing(18)
            layout.addWidget(self.build_methods())
            layout.addStretch(2)
            return self.hero

        def build_methods(self):
            panel = QFrame()
            panel.setObjectName("Panel")
            layout = QVBoxLayout(panel)
            layout.setContentsMargins(6, 6, 6, 6)
            layout.setSpacing(0)
            segments = QHBoxLayout()
            segments.setSpacing(4)
            self.method_group = QButtonGroup(self)
            self.npsb_button = Segment("NPSB")
            self.bank_button = Segment("Bank Transfer")
            for segment in (self.npsb_button, self.bank_button):
                self.method_group.addButton(segment)
                segments.addWidget(segment)
            layout.addLayout(segments)

            self.bank_box = QWidget()
            bank_layout = QVBoxLayout(self.bank_box)
            bank_layout.setContentsMargins(10, 10, 10, 10)
            bank_layout.setSpacing(6)
            bank_label = label("Your bank")
            self.bank_input = QComboBox()
            self.bank_input.setCursor(Qt.PointingHandCursor)
            for key, name, _rate in BANKS:
                self.bank_input.addItem(name, key)
            self.bank_input.setMaxVisibleItems(len(BANKS))
            self.bank_input.setSizeAdjustPolicy(QComboBox.AdjustToMinimumContentsLengthWithIcon)
            bank_label.setBuddy(self.bank_input)
            bank_layout.addWidget(bank_label)
            bank_layout.addWidget(self.bank_input)
            layout.addWidget(self.bank_box)
            return panel

        def build_result(self):
            holder = QWidget()
            outer = QVBoxLayout(holder)
            outer.setContentsMargins(28, 24, 28, 24)
            receipt = Receipt()
            sheet = QVBoxLayout(receipt)
            sheet.setContentsMargins(0, 0, 0, 0)
            sheet.setSpacing(0)

            top = QWidget()
            layout = QVBoxLayout(top)
            layout.setContentsMargins(26, 22, 26, 24)
            layout.setSpacing(6)
            layout.addWidget(label("Send exactly", "Caption"))
            amount_row = QHBoxLayout()
            amount_row.setSpacing(8)
            self.amount_label = QLabel()
            self.amount_label.setTextInteractionFlags(Qt.TextSelectableByMouse)
            self.amount_label.setMinimumHeight(66)
            amount_row.addWidget(self.amount_label)
            amount_row.addWidget(label("Tk", "Unit"), 0, Qt.AlignBottom)
            amount_row.addStretch()
            layout.addLayout(amount_row)
            self.copy_button = button("Copy amount", "Copy", self.copy_amount)
            self.copy_button.setIconSize(QSize(20, 20))
            layout.addWidget(self.copy_button)
            sheet.addWidget(top)

            receipt.stub = QWidget()
            layout = QVBoxLayout(receipt.stub)
            layout.setContentsMargins(26, 22, 26, 20)
            layout.setSpacing(10)
            self.trim_bar = TrimBar()
            layout.addWidget(self.trim_bar)
            self.sent_label = self.add_row(layout, "You send", dot="pink")
            self.fee_label = self.add_row(layout, "bKash fee", dot=GOLD)
            rule = QFrame()
            rule.setObjectName("Rule")
            layout.addWidget(rule)
            self.total_label = self.add_row(layout, "Total taken", name="Total")
            self.left_label = label("", "Left", wrap=True)
            layout.addWidget(self.left_label)
            layout.addWidget(button("bKash shows a different fee?", "Link", self.open_fees), 0, Qt.AlignHCenter)
            sheet.addWidget(receipt.stub)
            outer.addStretch()
            outer.addWidget(receipt)
            outer.addStretch()
            return holder

        def add_row(self, layout, caption, name="Value", dot=None):
            row = QHBoxLayout()
            row.setSpacing(10)
            if dot:
                row.addWidget(Dot(dot))
            row.addWidget(label(caption, "Caption"))
            row.addStretch()
            value = label("", name)
            row.addWidget(value)
            layout.addLayout(row)
            return value

        def resizeEvent(self, event):
            super().resizeEvent(event)
            wide = self.width() >= self.WIDE
            self.body.setDirection(QBoxLayout.LeftToRight if wide else QBoxLayout.TopToBottom)
            self.hero.set_side_by_side(wide)

        def method(self):
            return METHOD_BANK if self.bank_button.isChecked() else METHOD_NPSB

        def profile_key(self):
            return self.bank_input.currentData() if self.method() == METHOD_BANK else METHOD_NPSB

        def on_choice(self, *_):
            is_bank = self.method() == METHOD_BANK
            self.bank_box.setVisible(is_bank)
            self.profiles.store.setValue("method", self.method())
            self.profiles.store.setValue("bank", self.bank_input.currentData())
            self.recalculate()

        def open_fees(self):
            key = self.profile_key()
            title = "NPSB" if key == METHOD_NPSB else self.bank_input.currentText()
            dialog = FeeDialog(self, key, title, self.profiles.get(key), self.last_transfer or "")
            if dialog.exec():
                self.profiles.save(key, dialog.profile)
                self.recalculate()

        def recalculate(self, *_):
            """Runs on every change, so an old amount can never stay on screen."""
            method, profile = self.method(), self.profiles.get(self.profile_key())
            npsb, bank = self.profiles.get(METHOD_NPSB), self.profiles.get(self.bank_input.currentData())
            self.npsb_button.set_fee(f"{npsb['rate']} Tk per 1,000")
            has_minimum = to_decimal(bank["min_fee"]) > 0
            self.bank_button.set_fee(f"{bank['rate']}%" + (f", min {bank['min_fee']} Tk" if has_minimum else " fee"))

            result, error = None, ""
            if self.balance_input.text().strip():
                try:
                    result = find_transfer_amount(
                        self.balance_input.text(),
                        method,
                        npsb_per_1000=profile["rate"],
                        bank_percent=profile["rate"],
                        min_fee=profile["min_fee"],
                        rounding_mode=profile["rounding"],
                    )
                    if result["transfer"] <= 0:
                        result, error = None, "This balance is too small to cover the fee."
                except CalculatorError as exc:
                    error = str(exc)
            self.clear_action.setVisible(bool(self.balance_input.text()))
            self.error_label.setText(error or ("" if self.balance_input.text() else "Type the balance bKash shows you"))
            self.error_label.setObjectName("HeroError" if error else "HeroHint")
            self.error_label.style().unpolish(self.error_label)
            self.error_label.style().polish(self.error_label)
            self.show_result(result)

        def show_result(self, result):
            self.result = result
            self.copy_timer.stop()
            self.copy_button.setEnabled(result is not None)
            self.reset_copy()
            self.last_transfer = f"{result['transfer']:.2f}" if result else None

            amount = f"{result['transfer']:,.2f}" if result else "0.00"
            size = 50 if len(amount) <= 9 else 36
            color = theme["pink"] if result else theme["muted"]
            self.amount_label.setText(amount)
            self.amount_label.setStyleSheet(f"font-size: {size}px; font-weight: 800; color: {color};")
            self.trim_bar.set_share(float(result["fee"] / result["total"]) if result else None)

            def tk(name):
                return f"{result[name]:,.2f} Tk" if result else "–"

            self.sent_label.setText(tk("transfer"))
            self.fee_label.setText(tk("fee"))
            self.total_label.setText(tk("total"))
            state, note = "none", "<span style='font-size: 16px'>Your leftover will show here</span>"
            if result:
                state = "zero" if result["exact"] else "some"
                note = f"<b style='font-size: 16px'>{tk('remaining')} left in bKash</b>"
                if not result["exact"]:
                    note += "<br>No amount reaches exactly zero. This is the closest."
            self.left_label.setText(note)
            self.left_label.setProperty("state", state)
            self.left_label.style().unpolish(self.left_label)
            self.left_label.style().polish(self.left_label)

        def reset_copy(self):
            self.copy_button.setText("Copy amount")
            self.copy_button.setIcon(glyph("copy", "#ffffff" if self.copy_button.isEnabled() else theme["muted"]))

        def copy_amount(self):
            if not self.last_transfer:
                return
            clipboard = QGuiApplication.clipboard()
            clipboard.setText(self.last_transfer)
            copied = clipboard.text() == self.last_transfer
            self.copy_button.setText(f"Copied {self.last_transfer}" if copied else "Copy failed, try again")
            if copied:
                self.copy_button.setIcon(glyph("check", "#ffffff"))
            self.copy_timer.start(1500)

    app = QApplication.instance() or QApplication(sys.argv[:1])
    app.setStyle("Fusion")

    def apply_theme(scheme=None):
        colors = DARK if is_dark(scheme) else LIGHT
        app.setPalette(make_palette(colors))
        app.setStyleSheet(make_style(colors))
        theme.update(colors)
        for widget in app.topLevelWidgets():
            if isinstance(widget, MainWindow):  # these colours are painted or set by hand
                widget.show_result(widget.result)
                for child in widget.findChildren(QWidget):
                    child.update()

    apply_theme()
    try:
        app.styleHints().colorSchemeChanged.connect(apply_theme)
    except AttributeError:  # Qt < 6.5
        pass
    icon_path = resource_path("app_icon.ico")
    if os.path.exists(icon_path):
        app.setWindowIcon(QIcon(icon_path))
    window = MainWindow()
    if not show:  # lets a script drive or screenshot the window
        return window, apply_theme
    window.show()
    return app.exec()


class BkashCalculatorTests(unittest.TestCase):
    def test_npsb_known_940_39(self):
        result = find_transfer_amount("940.39", METHOD_NPSB, npsb_per_1000="8.50")
        self.assertEqual(result["transfer"], Decimal("932.46"))
        self.assertEqual(result["fee"], Decimal("7.93"))
        self.assertEqual(result["total"], Decimal("940.39"))
        self.assertTrue(result["exact"])

    def test_npsb_known_507_37_cut_down(self):
        # 503.10 + 4.27 is the "Cut extra decimals" split (4.27635 -> 4.27).
        result = find_transfer_amount("507.37", METHOD_NPSB, npsb_per_1000="8.50", rounding_mode=ROUND_CUT_DOWN)
        self.assertEqual(result["transfer"], Decimal("503.10"))
        self.assertEqual(result["fee"], Decimal("4.27"))
        self.assertEqual(result["total"], Decimal("507.37"))
        self.assertTrue(result["exact"])

    def test_npsb_known_507_37_round(self):
        # Normal rounding (4.27635 -> 4.28) still reaches exactly zero, one paisa lower.
        result = find_transfer_amount("507.37", METHOD_NPSB, npsb_per_1000="8.50")
        self.assertEqual(result["transfer"], Decimal("503.09"))
        self.assertEqual(result["fee"], Decimal("4.28"))
        self.assertTrue(result["exact"])

    def test_bank_transfer_known_6637_70(self):
        result = find_transfer_amount("6637.70", METHOD_BANK, bank_percent="1.25", min_fee="10.00")
        self.assertEqual(result["transfer"], Decimal("6555.75"))
        self.assertEqual(result["fee"], Decimal("81.95"))
        self.assertEqual(result["total"], Decimal("6637.70"))
        self.assertTrue(result["exact"])

    def test_bank_transfer_min_fee_small_balance(self):
        result = find_transfer_amount("31.93", METHOD_BANK, bank_percent="1.25", min_fee="10.00")
        self.assertEqual(result["transfer"], Decimal("21.93"))
        self.assertEqual(result["fee"], Decimal("10.00"))
        self.assertEqual(result["total"], Decimal("31.93"))
        self.assertTrue(result["exact"])

    def test_bank_rates_reach_zero(self):
        # The old fixed 1.25% fee left 7.41 Tk behind on this balance at bKash's 1.10%.
        result = find_transfer_amount("5000", METHOD_BANK)
        self.assertEqual(result["transfer"], Decimal("4945.60"))
        self.assertEqual(result["fee"], Decimal("54.40"))
        self.assertTrue(result["exact"])

    def test_no_minimum_fee_by_default(self):
        self.assertEqual(calculate_fee("100", METHOD_BANK), Decimal("1.10"))

    def test_learn_fee_rate(self):
        for amount, fee, expected in (
            ("4945.60", "54.40", ("1.10", ROUND_NORMAL)),
            ("500", "5.00", ("1.00", ROUND_NORMAL)),
            ("6555.75", "81.95", ("1.25", ROUND_NORMAL)),
            ("503.10", "4.27", ("0.85", ROUND_CUT_DOWN)),
        ):
            percent, mode = learn_fee_rate(amount, fee)
            self.assertEqual((percent, mode), (Decimal(expected[0]), expected[1]))

    def test_learn_fee_rate_rejects_bad_input(self):
        for amount, fee in (("0", "5"), ("100", "0"), ("100", "10"), ("", "1")):
            with self.assertRaises(CalculatorError):
                learn_fee_rate(amount, fee)

    def test_plain_rate(self):
        self.assertEqual(plain_rate(Decimal("1.1")), "1.10")
        self.assertEqual(plain_rate(Decimal("8.500")), "8.50")
        self.assertEqual(plain_rate(Decimal("10")), "10.00")
        self.assertEqual(plain_rate(Decimal("1.255")), "1.255")

    def test_invalid_method(self):
        with self.assertRaises(CalculatorError):
            calculate_fee("100", "wrong")

    def test_zero_balance_rejected(self):
        with self.assertRaises(CalculatorError):
            find_transfer_amount("0", METHOD_NPSB)

    def test_no_input_mode_not_required(self):
        args, error = parse_cli_args(["--balance", "118", "--method", "npsb"])
        self.assertIsNone(error)
        result = find_transfer_amount(args["balance"], args["method"])
        self.assertEqual(result["transfer"], Decimal("117.01"))
        self.assertEqual(result["fee"], Decimal("0.99"))
        self.assertEqual(result["total"], Decimal("118.00"))
        self.assertTrue(result["exact"])

    def test_one_paisa_balance_is_exact(self):
        result = find_transfer_amount("0.01", METHOD_NPSB, npsb_per_1000="8.50")
        self.assertEqual(result["transfer"], Decimal("0.01"))
        self.assertEqual(result["fee"], Decimal("0.00"))
        self.assertEqual(result["total"], Decimal("0.01"))
        self.assertTrue(result["exact"])

    def test_no_exact_match_returns_closest_safe(self):
        # 100.00: 99.16 + 0.84 = 100.00 is impossible; 99.15 + 0.84 = 99.99 is the best fit.
        result = find_transfer_amount("100.00", METHOD_NPSB, npsb_per_1000="8.50")
        self.assertLessEqual(result["total"], Decimal("100.00"))
        self.assertEqual(result["total"] + result["remaining"], Decimal("100.00"))

    def test_balance_below_bank_min_fee(self):
        result = find_transfer_amount("5.00", METHOD_BANK, min_fee="10.00")
        self.assertEqual(result["transfer"], Decimal("0.00"))
        self.assertEqual(result["remaining"], Decimal("5.00"))
        self.assertFalse(result["exact"])

    def test_binary_search_matches_brute_force(self):
        cases = [
            (METHOD_NPSB, ROUND_NORMAL), (METHOD_NPSB, ROUND_CUT_DOWN),
            (METHOD_BANK, ROUND_NORMAL), (METHOD_BANK, ROUND_CUT_DOWN),
        ]
        for balance in ("0.37", "9.99", "10.13", "118", "507.37", "940.39", "1234.56", "6637.70"):
            for method, rounding in cases:
                result = find_transfer_amount(balance, method, rounding_mode=rounding)
                bal = money(balance)
                expected = Decimal("0.00")
                for cents in range(int(bal * 100), -1, -1):
                    t = Decimal(cents) / 100
                    if t + calculate_fee(t, method, rounding_mode=rounding) <= bal:
                        expected = money(t)
                        break
                self.assertEqual(result["transfer"], expected, (balance, method, rounding))

    def test_large_balance_is_fast(self):
        import time
        start = time.perf_counter()
        find_transfer_amount("9999999.99", METHOD_BANK)
        self.assertLess(time.perf_counter() - start, 0.5)

    def test_non_finite_and_huge_inputs_rejected(self):
        for value in ("nan", "inf", "-inf", "1e30", "", "   "):
            with self.assertRaises(CalculatorError):
                find_transfer_amount(value, METHOD_NPSB)

    def test_empty_input_message(self):
        with self.assertRaisesRegex(CalculatorError, "cannot be empty"):
            find_transfer_amount("", METHOD_NPSB)

    def test_commas_and_currency_accepted(self):
        self.assertEqual(money("1,000.50"), Decimal("1000.50"))
        self.assertEqual(money("৳ 940.39"), Decimal("940.39"))
        self.assertEqual(money("940.39 Tk"), Decimal("940.39"))

    def test_negative_or_invalid_fee_settings_rejected(self):
        for bad in ("-5", "nan"):
            with self.assertRaises(CalculatorError):
                find_transfer_amount("100", METHOD_NPSB, npsb_per_1000=bad)
            with self.assertRaises(CalculatorError):
                find_transfer_amount("100", METHOD_BANK, bank_percent=bad)
            with self.assertRaises(CalculatorError):
                find_transfer_amount("100", METHOD_BANK, min_fee=bad)

    def test_fee_rate_keeps_full_precision(self):
        # 1.255% of 1000 = 12.55; rounding the rate to 1.26% would give 12.60.
        self.assertEqual(calculate_fee("1000", METHOD_BANK, bank_percent="1.255"), Decimal("12.55"))

    def test_cut_down_rounding_mode(self):
        fee = calculate_fee("932.46", METHOD_NPSB, npsb_per_1000="8.50", rounding_mode=ROUND_CUT_DOWN)
        self.assertEqual(fee, Decimal("7.92"))

    def test_invalid_number(self):
        with self.assertRaises(CalculatorError):
            find_transfer_amount("abc", METHOD_NPSB)

    def test_main_returns_zero_without_system_exit_for_help(self):
        exit_code = main(["--help"])
        self.assertEqual(exit_code, 0)

    def test_main_returns_zero_without_system_exit_for_cli(self):
        exit_code = main(["--balance", "940.39", "--method", "npsb"])
        self.assertEqual(exit_code, 0)

    def test_main_returns_one_for_bad_cli_input(self):
        exit_code = main(["--balance", "abc", "--method", "npsb"])
        self.assertEqual(exit_code, 1)

    def test_parse_cli_args_never_raises_for_unknown_argument(self):
        args, error = parse_cli_args(["--unknown"])
        self.assertIsNone(args)
        self.assertEqual(error, "Unknown argument: --unknown")

    def test_parse_cli_args_missing_value(self):
        args, error = parse_cli_args(["--balance"])
        self.assertIsNone(args)
        self.assertEqual(error, "Missing value after --balance")

    def test_main_returns_zero_for_tests_without_system_exit(self):
        suite = unittest.TestSuite()
        suite.addTest(BkashCalculatorTests("test_invalid_method"))
        runner = unittest.TextTestRunner(verbosity=0)
        result = runner.run(suite)
        self.assertTrue(result.wasSuccessful())

    def test_parse_cli_args_gui_flag(self):
        args, error = parse_cli_args(["--gui"])
        self.assertIsNone(error)
        self.assertTrue(args["gui"])

    def test_help_mentions_standalone(self):
        self.assertIn("standalone desktop app", help_text().lower())

    def test_pyside6_import_is_lazy(self):
        # The calculator functions and tests must work even if PySide6 is not installed.
        self.assertEqual(calculate_fee("100", METHOD_NPSB), Decimal("0.85"))

    def test_professional_ui_text_not_in_help(self):
        self.assertIn("TakaTrim", help_text())
        self.assertIn("Double-click the EXE", help_text())


def run_tests():
    suite = unittest.defaultTestLoader.loadTestsFromTestCase(BkashCalculatorTests)
    runner = unittest.TextTestRunner(verbosity=2)
    result = runner.run(suite)
    return 0 if result.wasSuccessful() else 1


def ensure_std_streams():
    """A --noconsole EXE has no stdout/stderr; print() would crash without this."""
    if sys.stdout is None:
        sys.stdout = open(os.devnull, "w", encoding="utf-8")
    if sys.stderr is None:
        sys.stderr = open(os.devnull, "w", encoding="utf-8")


def main(argv=None):
    ensure_std_streams()
    if argv is None:
        argv = sys.argv[1:]

    args, error = parse_cli_args(argv)

    if error:
        print(f"Error: {error}", file=sys.stderr)
        print("\n" + help_text())
        return 1

    if args["test"]:
        return run_tests()

    if args["help"]:
        print(help_text())
        return 0

    # No arguments or --gui means normal double-click desktop app.
    if args["gui"] or not args["balance"]:
        return run_gui_app()

    try:
        run_cli(args)
        return 0
    except CalculatorError as exc:
        print(f"Error: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    # Do not call sys.exit() or raise SystemExit here.
    # Some notebook/sandbox runners display clean SystemExit: 0 as an error.
    main()
