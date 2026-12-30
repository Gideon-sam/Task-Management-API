"""Sends many requests at the same moment to check nginx's rate limit.

nginx allows each client 5 requests a second and at most 5 at the same moment, so out of
20 requests sent together 5 pass and the other 15 get 429 Too Many Requests.

Usage (from this folder or anywhere):
    python rate_limit_test.py                      # 20 requests to http://localhost:8080/api/tasks/1
    python rate_limit_test.py 50                   # 50 requests
    python rate_limit_test.py 20 http://13.238.83.116:9001/api/tasks/1
    python rate_limit_test.py 20 http://localhost:8080/api/tasks/1 <token>

Without a token the requests that pass get 401 from the app. That still proves the point:
nginx counts every request, logged in or not, and answers 429 before the app sees it.
"""
import sys
import urllib.error
import urllib.request
from collections import Counter
from concurrent.futures import ThreadPoolExecutor

count = int(sys.argv[1]) if len(sys.argv) > 1 else 20
url = sys.argv[2] if len(sys.argv) > 2 else "http://localhost:8080/api/tasks/1"
token = sys.argv[3] if len(sys.argv) > 3 else None


def send_one(_):
    request = urllib.request.Request(url)
    if token:
        request.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(request, timeout=10) as response:
            return response.status
    except urllib.error.HTTPError as error:
        # 401, 404, 429 and so on arrive as HTTPError; we only want the status code.
        return error.code


# One thread per request, so they all leave at the same moment.
with ThreadPoolExecutor(max_workers=count) as pool:
    statuses = list(pool.map(send_one, range(count)))

print(f"Sent {count} requests at once to {url}")
for status, how_many in sorted(Counter(statuses).items()):
    meaning = {200: "OK", 401: "no token (passed nginx)", 429: "Too Many Requests (stopped by nginx)"}
    print(f"  {status}: {how_many}  {meaning.get(status, '')}")
