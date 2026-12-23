# TakaTrim

TakaTrim calculates the exact amount you need to transfer from bKash to your bank so your balance becomes zero, or as close to zero as possible.

It comes as a standalone Windows app (**TakaTrim.exe**, no installation needed) and an Android app (`TakaTrimMobile`).

## Preview

### Windows

<p align="center">
  <img src="docs/images/desktop-light.png" width="720" alt="TakaTrim on Windows, light mode">
</p>
<p align="center">
  <img src="docs/images/desktop-dark.png" width="720" alt="TakaTrim on Windows, dark mode">
</p>

### Android

<p align="center">
  <img src="docs/images/android-light.png" width="260" alt="TakaTrim on Android, light mode">
  <img src="docs/images/android-dark.png" width="260" alt="TakaTrim on Android, dark mode">
</p>

## Download

Get **TakaTrim.exe** (Windows) or **TakaTrim.apk** (Android) from the [latest release](https://github.com/Smokianlord/TakaTrim/releases/latest).

## Features

* Shows the exact amount to send as you type
* Supports NPSB and regular bKash to Bank transfers
* Separate, remembered fee for NPSB and for each bank
* Works out the right rate from a fee bKash showed you
* Light and dark mode, and layouts that fit small phones and small windows
* Accepts balances typed as `1,000.50`, `৳ 940.39` or `940.39 Tk`
* Copy calculated amount with one click
* Instant results, even for very large balances
* Works offline

## How to Use

1. Open `TakaTrim.exe`
2. Enter your current bKash balance
3. Choose **NPSB** or **Bank Transfer** (and your bank)
4. Copy the amount
5. Enter that amount in your bKash app

## Bank fees

The Bank Transfer fee depends on the bank. TakaTrim starts with the rates listed on bkash.com in December 2026: 1.10% for most banks, 1.00% for Agrani and Sonali, and 1.25% for Visa debit cards. NPSB starts at 8.50 Tk per 1,000 Tk.

If bKash shows a different fee, your balance will not reach zero. Click **bKash shows a different fee?**, type the amount and the fee from the bKash confirm screen, and choose **Work out the rate**, then **Save fee**. TakaTrim remembers it for that bank.

## Fee rounding

bKash fees often have more than 2 decimals (for example 4.27635 Tk). **Round normally** turns that into 4.28; **Cut extra decimals** turns it into 4.27. Both usually reach a zero balance, but the transfer amount can differ by 1 paisa. If bKash shows a fee 1 paisa different from TakaTrim, switch the rounding mode in **Fee settings**.

About 1 balance in 100 cannot reach exactly zero with any amount. TakaTrim then shows the closest one, which leaves 0.01 Tk.

## Build the Windows EXE

```powershell
py -m pip install PySide6 pyinstaller
.\build_exe.ps1
```

The EXE is written to `TakaTrim.exe` in the main folder (a working copy also stays in `dist\`).

Run the calculator tests:

```powershell
py bkash_zero_balance_desktop_app.py --test
```

## Android app

**TakaTrim.apk** in the main folder is a ready-to-install, optimized build. Copy it to your phone and open it (allow "Install unknown apps" for your file manager or browser when asked).

Rebuild it (also runs the calculator unit tests):

```powershell
.\build_apk.ps1
```

Or open `TakaTrimMobile` in Android Studio and run the `app` configuration. Calculator unit tests are in `app/src/test` (`TakaTrimCalculatorTest`).

## Important Note

Always check the final fee preview inside the official bKash app before confirming a transfer. Fees and rounding behavior may change.
