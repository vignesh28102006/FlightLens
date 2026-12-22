import os
from selenium import webdriver
from selenium.webdriver.common.by import By
from selenium.webdriver.support.ui import Select,WebDriverWait

options=webdriver.ChromeOptions()
options.add_argument("--headless=new")
options.add_argument("--window-size=1440,1250")
with webdriver.Chrome(options=options) as driver:
    driver.get("http://127.0.0.1:18082/")
    driver.find_element(By.NAME,"username").send_keys("analyst")
    driver.find_element(By.NAME,"password").send_keys(os.environ["LENS_PASSWORD"])
    driver.find_element(By.CSS_SELECTOR,"button").click()
    wait=WebDriverWait(driver,40)
    def find(name):
        return driver.find_element(By.ID,name)
    wait.until(lambda _: "Cancellation rate" in find("title").text)
    assert len(driver.find_elements(By.CLASS_NAME,"result"))==10
    driver.save_screenshot("dashboard.png")
    Select(find("mode")).select_by_value("query")
    find("question").clear()
    find("question").send_keys("FLIGHTS BY MONTH")
    find("run").click()
    wait.until(lambda _:find("compiled").text=="FLIGHTS BY MONTH")
    assert len(driver.find_elements(By.CLASS_NAME,"result"))==3
    assert "591,767" in find("chart").text
    print("Verified signed-in dashboard, query switch and month totals")
