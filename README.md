# ABS QuickStats Extractor

Simple Java tool to extract **health conditions, demographics, and population data** from ABS Census QuickStats.

---

## 🚀 What This Project Does

- Extracts **health condition data** (e.g., arthritis, diabetes)
- Extracts **population summary** (total, male, female, median age)
- Extracts **age group breakdown**
- Supports:
  - **POA (postal code) mode**
  - **Area search mode (SA2, LGA, etc.)**
- Outputs clean **CSV files**
- Uses **caching + rate limiting** for stability

---

## ⚙️ Prerequisites

- Java 17+
- Maven 3.6+

---

## ▶️ How to Run (Local)

### 1. Make Scripts Executable [IMPORTANT]
#### execute below command for permission denied error when running `./run.sh`
```bash
chmod +x run.sh quickstart.sh
```

### 2. Run (Easiest)
```bash
./quickstart.sh
```

---

## 📌 Default Run (Preferred)
```bash
./run.sh
```

---

## 🔧 Custom Run
```bash
./run.sh input.txt output.csv
```

---

## 🌍 Area Search Mode
```bash
./run.sh --area-health areas.txt output.csv 2021
```

---

## 📥 Input
Place files in `input/`:
```
3271
3053
```

---

## 📤 Output
- health_conditions_output.csv
- demographics_output.csv

---

## ⚙️ Config
Edit:
```
src/main/resources/application.properties
```

---

## 🏗️ Build
```bash
mvn clean compile
mvn clean package
```

---

## 🛠️ Troubleshooting
- chmod +x run.sh
- create input/output folders

---

## ✅ Summary
Simple → Fast → Ready CSV output
