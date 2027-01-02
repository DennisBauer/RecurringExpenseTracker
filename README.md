<p align="center"><img src="fastlane/metadata/android/en-US/images/icon.png" width="150"></p> 
<h2 align="center"><b>Recurring Expense Tracker</b></h2>
<h4 align="center">A Material You recurring expense tracker, allowing you to keep track of your monthly spending.
</h4>

[![GitHub releases](https://img.shields.io/github/release/DennisBauer/RecurringExpenseTracker?style=for-the-badge)](https://github.com/DennisBauer/RecurringExpenseTracker/releases/latest)
[![GitHub issues](https://img.shields.io/github/issues/DennisBauer/RecurringExpenseTracker?style=for-the-badge)](https://github.com/DennisBauer/RecurringExpenseTracker/issues)
[![GitHub forks](https://img.shields.io/github/forks/DennisBauer/RecurringExpenseTracker?style=for-the-badge)](https://github.com/DennisBauer/RecurringExpenseTracker/network)
[![GitHub stars](https://img.shields.io/github/stars/DennisBauer/RecurringExpenseTracker?style=for-the-badge)](https://github.com/DennisBauer/RecurringExpenseTracker/stargazers)
[![GitHub license](https://img.shields.io/github/license/DennisBauer/RecurringExpenseTracker?style=for-the-badge)](https://github.com/DennisBauer/RecurringExpenseTracker/blob/main/LICENSE)
[![Github all releases](https://img.shields.io/github/downloads/DennisBauer/RecurringExpenseTracker/total.svg?style=for-the-badge)](https://github.com/DennisBauer/RecurringExpenseTracker/releases)

## About

As the name suggests, this app focuses on recurring expenses like rent, insurance, subscriptions, and other regular payments.
Built with Kotlin Multiplatform and Material You design principles, it provides a simple yet powerful way to track and visualize your recurring financial commitments.
The app is designed to be intuitive and straightforward, helping you understand exactly where your money goes each month.
My idea is to add new features iteratively, and I'm happy for any contribution. Feel free to make feature requests or report bugs if you find any.

## Features

### 💰 Expense Management
- **Recurring Expenses Tracking**: Track expenses with daily, weekly, monthly, or yearly recurrence patterns
- **First Payment Date**: Define when an expense starts to accurately calculate upcoming payments
- **Monthly Cost Calculation**: Automatically converts all expenses to monthly equivalents for easy comparison, with weekly and yearly totals
- **Expense Details**: See the next payment, what you paid so far, the cost per week, month and year, and all payments of an expense
- **Price History**: Let a new price apply from a date on, in the past or in the future, while earlier payments keep their price
- **Duplicate & Archive**: Copy similar expenses and archive the ones you no longer pay; expenses with an end date are archived automatically

### 🏷️ Organization & Customization
- **Tags System**: Organize expenses with customizable tags and see the number of expenses and the monthly cost of each tag
- **Tag Ring**: See on the home screen which tags your money goes to, and tap a tag to filter expenses and totals
- **Extended Color Palette**: Choose from an expanded color palette or use the custom color picker
- **List and Grid Views**: Switch between list and grid layouts to view your expenses
- **Themes**: Light, dark and AMOLED theme, with Material You colors on Android 12 and newer
- **Tablets and Wide Windows**: The list and the details of an expense are shown side by side

### 💱 Multi-Currency Support
- **170+ Currencies**: Support for a wide range of global currencies
- **Currency Per Expense**: Define different currencies for individual expenses
- **Exchange Rate Calculations**: Automatic conversion to your default currency with regularly updated exchange rates

### 📅 Upcoming Payments
- **Payment Timeline**: See when each expense will be due, from 1 month up to 10 years ahead
- **Month Overview**: See for each month what is paid, overdue and still to pay
- **Manual Confirmation**: Mark payments as paid yourself; they stay visible as overdue until you do

### 🔔 Notifications & Reminders
- **Payment Notifications**: Get notified about upcoming expenses
- **Multiple Reminders**: Set multiple reminder times for each expense
- **Customizable Alerts**: Configure when and how you want to be reminded

### 🔐 Privacy & Security
- **Biometric App Lock**: Secure your financial data with fingerprint or face unlock
- **Local Data Storage**: All data stays on your device
- **Backup & Restore**: Back up expenses and settings to a single file and restore it on Android, iOS, desktop or web
- **Encrypted Backups**: Optionally protect backups with a password (backups in the old `.rexp` format can still be restored on Android)
- **Sync between devices**: Keep Android and desktop in sync through one file in a folder that your own cloud or sync app (Nextcloud, Syncthing, Google Drive, OneDrive, ...) keeps up to date; no server of ours involved
- **No Tracking**: No analytics, no ads, no data collection

### 🤖 Android Features
- **Home Screen Widget**: View upcoming payments directly from your home screen
- **Widget Customization**: Choose transparent or opaque widget backgrounds
- **Android 15 Widget Previews**: Enhanced widget preview support

### 🌍 Internationalization
- **20+ Languages**: Extensive translation support through community contributions
- **Community-Driven Translations**: Help translate the app on [Weblate](https://hosted.weblate.org/engage/recurringexpensetracker/)

### 💡 Advanced Use Cases

#### Net Income Tracking
Track your net income and available funds by entering recurring income (salary, allowances, etc.) as **negative expenses**:
- Your total shows **net available funds** after all recurring expenses
- Income and expenses in one unified view
- Clear picture of your monthly financial situation

**Example:** Monthly Salary `-3000` + Rent `1200` + Insurance `150` = `-1650` available

## 🚀 Download
### Android
[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on-en.svg"
     alt="Get it on F-Droid"
     width="200">](https://f-droid.org/de/packages/de.dbauer.expensetracker/)
[<img src="assets/IzzyOnDroid.png"
     alt="Get it on IzzyOnDroid"
     width="200">](https://apt.izzysoft.de/fdroid/index/apk/de.dbauer.expensetracker)
[<img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png"
     alt="Download from Google Play"
     width="200">](https://play.google.com/store/apps/details?id=de.dbauer.expensetracker)
[<img src="assets/get-it-on-github.png"
     alt="Download from GitHub"
     width="200">](https://github.com/DennisBauer/RecurringExpenseTracker/releases/latest)

### iOS
The app compiles for iOS and works fine, but I do not have an Apple developer account to publish it. That's why it can only be used when compiled locally. Let me know if you have an idea how to solve this problem without paying a $99 annual fee to Apple.

### Desktop platforms (Windows, Linux and macOS)
The app compiles and works for all 3 desktop OS platforms. I'll look into how to publish a version for those platforms in the future.

## 📸 Screenshots
<table>
  <tr>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01.png" alt="Home screen with the monthly total, a ring with the share of each tag and the list of expenses"/></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02.png" alt="Upcoming payments as a timeline with an overview of the current month"/></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03.png" alt="Details of an expense with its next payment and price history"/></td>
  </tr>
  <tr>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04.png" alt="Form for adding an expense"/></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/05.png" alt="Widget with upcoming payments and reminder notifications"/></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/06.png" alt="Sync between devices, and the home screen in the dark theme"/></td>
  </tr>
</table>

## 🤝 Contributing
You have ideas on how to improve this app and want to making it even better?
Feel free to contribute by submitting ideas, <a href="https://hosted.weblate.org/engage/recurringexpensetracker/">add missing translations</a> or even checkout the project and implement the changes yourself. You can build the app like any other normal Android project by using Android Studio.

## ☕ Donate
Donations can be made at:
* https://liberapay.com/DennisBauer

Contributions in any form are welcome!

## 🌐 Translations
<a href="https://hosted.weblate.org/engage/recurringexpensetracker/">
<img src="https://hosted.weblate.org/widget/recurringexpensetracker/recurringexpensetracker/multi-auto.svg" alt="Translation status" />
</a>

## ⭐ Star History
<a href="https://www.star-history.com/?repos=DennisBauer%2FRecurringExpenseTracker&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=DennisBauer/RecurringExpenseTracker&type=date&theme=dark&legend=top-left&sealed_token=pC0mjfm0qW8z4EI4hmtsGtnSKuLV5UiqOPSwCrsDp13EwT6Kp1klqEax-_B2jj-UsvW8T7a4GqDuRU1hh4U8QOH8N4brtnGh9Hb__OJCf9nogZRdESyaBgQMZ5EpVXtOxNcKHt2uOgXLvFnU1pgN4P7r3ZGiYjfr1txIeWOPwcI7fFGvBttHpDyFFMLU" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=DennisBauer/RecurringExpenseTracker&type=date&legend=top-left&sealed_token=pC0mjfm0qW8z4EI4hmtsGtnSKuLV5UiqOPSwCrsDp13EwT6Kp1klqEax-_B2jj-UsvW8T7a4GqDuRU1hh4U8QOH8N4brtnGh9Hb__OJCf9nogZRdESyaBgQMZ5EpVXtOxNcKHt2uOgXLvFnU1pgN4P7r3ZGiYjfr1txIeWOPwcI7fFGvBttHpDyFFMLU" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=DennisBauer/RecurringExpenseTracker&type=date&legend=top-left&sealed_token=pC0mjfm0qW8z4EI4hmtsGtnSKuLV5UiqOPSwCrsDp13EwT6Kp1klqEax-_B2jj-UsvW8T7a4GqDuRU1hh4U8QOH8N4brtnGh9Hb__OJCf9nogZRdESyaBgQMZ5EpVXtOxNcKHt2uOgXLvFnU1pgN4P7r3ZGiYjfr1txIeWOPwcI7fFGvBttHpDyFFMLU" />
 </picture>
</a>
