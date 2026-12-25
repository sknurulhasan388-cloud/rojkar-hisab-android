# রোজকার হিসাব — Offline Android App

একটি সম্পূর্ণ অফলাইন (Zero-permission) Android দৈনন্দিন খরচার হিসাব অ্যাপ। আপনার সব ডেটা শুধু আপনার ফোনের ভেতরেই সেভ থাকে।

## ডাউনলোড (APK) — ১ ক্লিকে সরাসরি ফোনে
- **ডিরেক্ট ডাউনলোড লিংক:** https://github.com/sknurulhasan388-cloud/rojkar-hisab-android/raw/main/RojkarHisab-offline.apk
- **ফাইল পেজ:** https://github.com/sknurulhasan388-cloud/rojkar-hisab-android/blob/main/RojkarHisab-offline.apk

> ডাউনলোড হলে ফোনের **`Files` → `Download` → `RojkarHisab-offline.apk`** এ ট্যাপ করে ইনস্টল করুন।  
> SHA-256: `2f259588335b1bef75dcf4e21979e40b8038f70fc901eba861bd7d4b8aaa8fc6`

## ফিচার
- **১০০% অফলাইন:** কোনো `INTERNET` বা Storage পারমিশন নেই।
- **PhonePe / GPay / Paytm / UPI Direct Auto-Add:** টেক্সট বা রিসিট (ছবি + টেক্সট) শেয়ার করলেই সরাসরি অটো-অ্যাড হয়।
- **ডুপ্লিকেট প্রোটেকশন:** UTR / UPI Ref ID চেক করে ডাবল এন্ট্রি আটকায়।
- **Undo (`বাতিল`):** ভুল করে যোগ হলে ১ ট্যাপে বাতিল করা যায়।
- **ইমেজ-অনলি রিসিট প্রিভিউ:** টেক্সট ছাড়া শুধু ছবি শেয়ার করলে ছবির প্রিভিউ ফর্মের উপরেই দেখা যায়।
- **নিরাপদ লোকাল ব্যাকআপ:** ফোনের প্রাইভেট `expenses.json` ফাইলে অ্যাটমিক সেভ + CSV (UTF-8 BOM) ও JSON ব্যাকআপ/রিস্টোর।
- **ডার্ক মোড ও বাংলা UI:** Android `7.0` (API 24) থেকে Android `15+` (API 35) সাপোর্টেড।

## বিল্ড করার নিয়ম
```bash
KEY_PASS="your-keystore-password" ./build.sh
```
