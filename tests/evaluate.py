"""Independent CSV reference arithmetic, HTTP checks and local model evaluation."""
import csv
import gzip
import json
import os
import re
import sys
import time
from collections import defaultdict
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path
import requests

base="http://127.0.0.1:"+os.getenv("SERVER_PORT","18082")
def login():
    s=requests.Session()
    html=s.get(base+"/login",timeout=10).text
    token=re.search('name="_csrf"[^>]+value="([^"]+)"',html)[1]
    s.post(base+"/login",data={"username":"analyst","password":os.environ["LENS_PASSWORD"],
           "_csrf":token},timeout=10)
    state=s.get(base+"/api/session",timeout=10).json()
    s.headers["X-CSRF-TOKEN"]=state["token"]
    return s,state

def wait_for_import():
    for _ in range(120):
        try:
            s,state=login()
            if len(state["months"])==3:
                return s,state
        except (requests.RequestException,IndexError,KeyError):
            pass
        time.sleep(2)
    raise RuntimeError("Import did not complete")

# Each pair stores [numerator, denominator] for one group.
def reference():
    tables=[defaultdict(lambda:[0,0]) for _ in range(9)]
    sizes={i:defaultdict(int) for i in (0,1,5)}
    total=0
    def add(i,key,num,den):
        row=tables[i][key]
        row[0]+=num
        row[1]+=den
    for file in sorted(Path("data").glob("*.csv.gz")):
        with gzip.open(file,"rt") as stream:
            rows=csv.reader(stream)
            next(rows)
            for date,air,org,dst,dep,arr,cancel,div,*causes in rows:
                total+=1
                m=date[:7]
                sizes[0][air]+=1
                sizes[1][org]+=1
                sizes[5][dst]+=1
                add(0,air,int(float(cancel))*100,1)
                if dep: add(1,org,int(float(dep)),1)
                if arr:
                    a=int(float(arr))
                    add(2,m,a,1)
                    add(5,dst,100*(a>=15),1)
                if all(causes):
                    amounts=list(map(float,causes))
                    add(3,m,int(amounts[0])*100,int(sum(amounts)))
                if org=="JFK": add(4,air,1,0)
                add(6,m,1,0)
                if m=="2024-02" and org=="ORD": add(7,air,1,0)
                if air=="AA" and arr: add(8,m,int(float(arr)),1)
    expected=[]
    for i,table in enumerate(tables):
        expected.append({key:float((Decimal(n)/Decimal(d or 1)).quantize(Decimal(".01"),rounding=ROUND_HALF_UP))
                         for key,(n,d) in table.items() if i not in sizes or sizes[i][key]>=1000})
    return total,expected

def ask(s,mode,text):
    start=time.perf_counter()
    r=s.post(base+"/api/query",json={"input":text,"mode":mode},timeout=105)
    return r,round((time.perf_counter()-start)*1000,1)

def main():
    s,state=wait_for_import()
    total,expected=reference()
    assert total==sum(m["rows_loaded"] for m in state["months"])
    queries=list(state["examples"].values())+["FLIGHTS BY MONTH",
        "FLIGHTS BY AIRLINE WHERE ORIGIN=ORD AND MONTH=2024-02 LIMIT 5",
        "ARRIVAL BY MONTH WHERE AIRLINE=AA"]
    cases=[]
    for i,text in enumerate(queries):
        r,ms=ask(s,"query",text)
        r.raise_for_status()
        rows=r.json()["rows"]
        assert rows
        for row in rows:
            assert row["value"]==expected[i][row["label"]],(text,row)
        sign=1 if i==5 else -1
        top=sorted(expected[i],key=lambda k:(sign*expected[i][k],k))[:5 if i==7 else 10]
        assert [row["label"] for row in rows]==top
        cases.append(dict(query=text,groups=len(rows),http_ms=ms,rows=rows))
        print("Verified",text,len(rows),flush=True)
    for i,question in enumerate(state["examples"]):
        r,_=ask(s,"guided",question)
        assert r.json()["rows"]==cases[i]["rows"]
    _,other=login()
    assert not other["history"]
    assert len(s.get(base+"/api/session",timeout=10).json()["history"])==10
    for invalid in ["ARRIVAL BY MONTH LIMIT 100","FLIGHTS BY DAY","FLIGHTS BY ORIGIN WHERE MONTH=2024-04"]:
        assert ask(s,"query",invalid)[0].status_code==400
    Path("evaluation.json").write_text(json.dumps(dict(records=total,cases=cases),indent=2))
    if "--model" in sys.argv:
        assert state["model"]
        prompts=[("How many flights were there per month?",6),
                 ("Show the average arrival delay by month.",2),
                 ("List the top five airlines by number of flights departing ORD in February 2024.",7),
                 ("Show monthly average arrival delay for AA.",8),
                 ("Rank airlines by flight count from JFK, top 10.",4),
                 ("What percentage of total attributed delay minutes was due to weather by month?",3),
                 ("Which carriers have the highest cancellation percentages with at least 1000 flights?",0),
                 ("Rank origin airports by average departure delay with at least 1000 flights.",1),
                 ("Which destinations had the lowest late arrival rates with at least 1000 flights?",5)]
        results=[]
        for prompt,i in prompts:
            r,ms=ask(s,"model",prompt)
            data=r.json()
            item=dict(prompt=prompt,expected=queries[i],translated=data.get("query"),
                      model=data.get("source"),match=data.get("rows")==cases[i]["rows"],ms=ms)
            print(item,flush=True)
            results.append(item)
            Path("model.json").write_text(json.dumps(results,indent=2))

if __name__=="__main__":
    main()
