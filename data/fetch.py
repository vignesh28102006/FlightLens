"""Rebuild the compact dataset from BTS monthly archives, using only Python 3."""
import csv, gzip, io, pathlib, zipfile, subprocess, hashlib

root = pathlib.Path(__file__).resolve().parents[1]
cache = root / ".local"
cache.mkdir(exist_ok=True)
columns = "FlightDate Reporting_Airline Origin Dest DepDelay ArrDelay Cancelled Diverted WeatherDelay CarrierDelay NASDelay SecurityDelay LateAircraftDelay".split()
for month in (1, 2, 3):
    archive = cache / f"{month}.zip"
    url = f"https://transtats.bts.gov/PREZIP/On_Time_Reporting_Carrier_On_Time_Performance_1987_present_2024_{month}.zip"
    if not zipfile.is_zipfile(archive):
        subprocess.run(["curl","-fLsS","--retry","3","--max-time","300",url,"-o",str(archive)],check=True)
    with zipfile.ZipFile(archive) as z:
        name = next(n for n in z.namelist() if n.lower().endswith(".csv"))
        rows = csv.reader(io.TextIOWrapper(z.open(name),encoding="utf-8-sig",errors="replace"))
        header = next(rows)
        indexes = [header.index(c) for c in columns]
        output = root / "data" / f"2024-0{month}.csv.gz"
        with gzip.GzipFile(str(output),"wb",mtime=0,compresslevel=6) as dest:
            dest.write((",".join(columns)+"\n").encode())
            for count,row in enumerate(rows,1):
                values = [row[i].removesuffix(".00") for i in indexes]
                dest.write((",".join(values)+"\n").encode("ascii"))
        print(url,count,hashlib.sha256(archive.read_bytes()).hexdigest(),flush=True)
