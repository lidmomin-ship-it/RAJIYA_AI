# RAJIYA AI — Android Project (Kotlin + Jetpack Compose + Gemini)

এটি একটি সম্পূর্ণ নতুন, ক্লিন ও মডিউলার Android AI অ্যাসিস্ট্যান্ট প্রজেক্ট (**RAJIYA AI**)।

## ১. সরাসরি ফোনে APK বানানোর সীমাবদ্ধতা (সত্যি কথা)
- **Termux** দিয়ে ফোনে কোড এডিট, GitHub-এ পুশ ও পাইথন/স্ক্রিপ্ট চালানো যায়।
- কিন্তু **Jetpack Compose + Material 3 + Android Gradle Plugin** সরাসরি ৪ জিবি র‍্যামের ফোনে বিল্ড করতে গেলে সাধারণত **RAM/Storage ও SDK কম্প্যাটিবিলিটির কারণে ব্যর্থ হয়**।
- তাই কম্পিউটার ছাড়া **সবচেয়ে নির্ভরযোগ্য উপায়** হলো এই প্রজেক্টটা **GitHub**-এ আপলোড করা—ভেতরে থাকা `.github/workflows/build_apk.yml` ফাইলটি **বিনামূল্যে ক্লাউডে APK বিল্ড করে** ডাউনলোডের জন্য রেডি করে দেবে!

## ২. GitHub Actions দিয়ে ফোন থেকেই APK বানানোর নিয়ম (কোনো পিসি লাগবে না)
1. **GitHub**-এ গিয়ে একটি নতুন Repository খোলো (যেমন `RAJIYA_AI`)।
2. এই ZIP ফাইলটা আনজিপ করে সব ফাইল (অবশ্যই `.github/workflows/build_apk.yml` সহ) রিপোজিটরিতে আপলোড করো।
3. **Actions** ট্যাবে যাও → **Build RAJIYA AI APK** → **Run workflow** চাপো।
4. বিল্ড শেষ হলে নিচের **Artifacts** থেকে **`RAJIYA-AI-debug-apk`** ডাউনলোড করে আনজিপ করে ফোনে ইনস্টল করো।

## ৩. Termux সেটআপ কমান্ড (প্রজেক্ট এডিট ও GitHub পুশের জন্য)
```bash
pkg update && pkg upgrade -y
pkg install git unzip nano -y
termux-setup-storage
cd ~/storage/downloads
unzip RAJIYA_AI_Android_Project.zip -d ~/RAJIYA_AI
cd ~/RAJIYA_AI
git init
git add .
git commit -m "Initial RAJIYA AI project"
```

## ৪. Android Studio দিয়ে বিল্ড (পিসি থাকলে)
1. Android Studio খুলে **Open** থেকে `RAJIYA_AI` ফোল্ডারটি সিলেক্ট করো।
2. Gradle Sync শেষ হলে **Build → Build Bundle(s) / APK(s) → Build APK(s)** চাপো।

## ৫. Gemini API Key সেটআপ
- অ্যাপ ওপেন করে **Settings (⚙)** আইকনে যাও।
- **GET FREE API KEY** বাটন থেকে `https://aistudio.google.com/app/apikey`-এ গিয়ে ফ্রি কি নাও।
- **Save API Key** → **Test Connection** চাপো।
- কি-টা **`EncryptedSharedPreferences`** দিয়ে ফোনেই সুরক্ষিত থাকে, কোথাও হার্ডকোড করা নেই।
