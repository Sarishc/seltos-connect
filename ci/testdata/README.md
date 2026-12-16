# Real-world test data

Recordings from real cars, used by the unit tests (`app/src/test`) and the emulator test (`ci/e2e.sh`)
so the app is exercised with readings a real engine and a real GPS produced. Neither car is a Seltos.

| File | What | Source |
|---|---|---|
| `etios_drive_replay.csv` | 15 min of a cold-start city drive, 1 Hz OBD-II: RPM, speed, throttle, load, coolant, MAP, intake air, battery voltage, fuel level, fuel trims. Toyota Etios 2014, 1.5 L petrol (no MAF sensor). | carOBD dataset by eron93br, from the master thesis *Detecting Anomalies in the Engine Coolant Sensor Using One-Class Classifiers* (IEEE, https://ieeexplore.ieee.org/abstract/document/8891367). https://github.com/eron93br/carOBD (`obdiidata/long12.csv`, first 900 rows). Open source; the author asks that the article be cited. |
| `ved_trip_gps_obd.csv` | One 7-minute, 3.9 km trip in Ann Arbor with three traffic-light waits: GPS position, speed, MAF, RPM, load, fuel trims. | Vehicle Energy Dataset (VED), G. S. Oh, D. J. Leblanc, H. Peng, https://github.com/gsoh/VED, Apache License 2.0 (`VED_171101_week.csv`, vehicle 494, trip 1015). Columns renamed and time made relative. |

Columns (blank = not recorded): `t_s` seconds from the start, `rpm`, `speed` km/h, `throttle` %, `load` %,
`coolant` °C, `map` kPa, `iat` °C, `volts` V, `fuel` %, `stft` / `ltft` %, `maf` g/s, `lat` / `lon` degrees.

Photos for the AI tools are downloaded by `ci/e2e.sh` at run time from fixed commits and are not stored here:
a dashboard with warning lights on (github.com/kamalnaserMS/vehicle-dashboard-warning-light-detection, `test8.jpg`),
a petrol-station receipt and a motor-parts invoice (ICDAR 2019 SROIE receipts via github.com/zzzDavid/ICDAR-2019-SROIE,
`data/img/181.jpg` and `007.jpg`).
