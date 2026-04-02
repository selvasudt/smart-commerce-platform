#!/usr/bin/env python3
"""
Smart Commerce Platform — Load Test Script
Simulates concurrent users hitting all service endpoints.
Usage: python load_test.py [--base-url URL] [--users N] [--duration SECONDS]
"""

import argparse
import json
import random
import statistics
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass, field
from typing import Dict, List
import urllib.request
import urllib.error

BASE_URL = "http://localhost:8080"

@dataclass
class RequestResult:
    endpoint: str
    method: str
    status: int
    latency_ms: float
    success: bool
    error: str = ""

@dataclass
class LoadTestStats:
    results: List[RequestResult] = field(default_factory=list)
    start_time: float = 0
    end_time: float = 0

    def add(self, result: RequestResult):
        self.results.append(result)

    def report(self):
        duration = self.end_time - self.start_time
        total = len(self.results)
        successes = sum(1 for r in self.results if r.success)
        failures = total - successes
        latencies = [r.latency_ms for r in self.results if r.success]

        print("\n" + "=" * 70)
        print("LOAD TEST RESULTS")
        print("=" * 70)
        print(f"Duration:        {duration:.2f}s")
        print(f"Total Requests:  {total}")
        print(f"Successful:      {successes}")
        print(f"Failed:          {failures}")
        print(f"Error Rate:      {(failures/total*100) if total > 0 else 0:.1f}%")
        print(f"Throughput:      {total/duration:.1f} req/s")

        if latencies:
            latencies.sort()
            print(f"\nLatency (ms):")
            print(f"  Min:    {min(latencies):.1f}")
            print(f"  Avg:    {statistics.mean(latencies):.1f}")
            print(f"  Median: {statistics.median(latencies):.1f}")
            print(f"  P95:    {latencies[int(len(latencies)*0.95)]:.1f}")
            print(f"  P99:    {latencies[int(len(latencies)*0.99)]:.1f}")
            print(f"  Max:    {max(latencies):.1f}")

        # Per-endpoint breakdown
        endpoints = {}
        for r in self.results:
            key = f"{r.method} {r.endpoint}"
            if key not in endpoints:
                endpoints[key] = {"total": 0, "success": 0, "latencies": []}
            endpoints[key]["total"] += 1
            if r.success:
                endpoints[key]["success"] += 1
                endpoints[key]["latencies"].append(r.latency_ms)

        print(f"\nPer-Endpoint Breakdown:")
        print(f"{'Endpoint':<45} {'Total':>6} {'OK':>6} {'Avg(ms)':>8} {'P95(ms)':>8}")
        print("-" * 80)
        for endpoint, data in sorted(endpoints.items()):
            avg = statistics.mean(data["latencies"]) if data["latencies"] else 0
            p95 = sorted(data["latencies"])[int(len(data["latencies"])*0.95)] if data["latencies"] else 0
            print(f"{endpoint:<45} {data['total']:>6} {data['success']:>6} {avg:>8.1f} {p95:>8.1f}")
        print("=" * 70)


def make_request(url, method="GET", data=None, headers=None) -> RequestResult:
    """Make an HTTP request and measure latency."""
    if headers is None:
        headers = {"Content-Type": "application/json"}

    start = time.time()
    try:
        if data:
            req = urllib.request.Request(url, data=json.dumps(data).encode(), headers=headers, method=method)
        else:
            req = urllib.request.Request(url, headers=headers, method=method)

        with urllib.request.urlopen(req, timeout=10) as response:
            response.read()
            latency = (time.time() - start) * 1000
            return RequestResult(
                endpoint=url.replace(BASE_URL, ""),
                method=method,
                status=response.status,
                latency_ms=latency,
                success=True
            )
    except urllib.error.HTTPError as e:
        latency = (time.time() - start) * 1000
        return RequestResult(
            endpoint=url.replace(BASE_URL, ""),
            method=method,
            status=e.code,
            latency_ms=latency,
            success=e.code < 500,
            error=str(e)
        )
    except Exception as e:
        latency = (time.time() - start) * 1000
        return RequestResult(
            endpoint=url.replace(BASE_URL, ""),
            method=method,
            status=0,
            latency_ms=latency,
            success=False,
            error=str(e)
        )


def register_user(base_url, user_num):
    """Register a test user."""
    return make_request(
        f"{base_url}/api/v1/auth/register",
        method="POST",
        data={
            "name": f"LoadTest User {user_num}",
            "email": f"loadtest{user_num}_{random.randint(1000,9999)}@test.com",
            "password": "TestPassword123!"
        }
    )


def login_user(base_url, email="loadtest@test.com", password="TestPassword123!"):
    """Login and return auth token."""
    try:
        data = json.dumps({"email": email, "password": password}).encode()
        req = urllib.request.Request(
            f"{base_url}/api/v1/auth/login",
            data=data,
            headers={"Content-Type": "application/json"},
            method="POST"
        )
        with urllib.request.urlopen(req, timeout=10) as response:
            body = json.loads(response.read())
            return body.get("data", {}).get("accessToken")
    except Exception:
        return None


def simulate_user(base_url, user_id, stats):
    """Simulate a single user's shopping journey."""
    headers = {"Content-Type": "application/json"}

    # 1. Register
    result = register_user(base_url, user_id)
    stats.add(result)

    # 2. Browse products (public)
    result = make_request(f"{base_url}/api/v1/products?page=0&size=10", headers=headers)
    stats.add(result)

    # 3. Search products
    queries = ["laptop", "headphones", "camera", "phone", "tablet"]
    query = random.choice(queries)
    for search_type in ["semantic", "keyword", "hybrid"]:
        result = make_request(
            f"{base_url}/api/v1/search?q={query}&type={search_type}&limit=5",
            headers=headers
        )
        stats.add(result)

    # 4. Browse categories
    result = make_request(f"{base_url}/api/v1/categories", headers=headers)
    stats.add(result)

    # 5. View specific product pages
    for pid in [1, 2, 3]:
        result = make_request(f"{base_url}/api/v1/products/{pid}", headers=headers)
        stats.add(result)

    # Latency simulation
    time.sleep(random.uniform(0.1, 0.5))


def run_load_test(base_url, num_users, duration_seconds):
    """Run the load test with concurrent users."""
    print(f"\n🚀 Starting Load Test")
    print(f"   Base URL:  {base_url}")
    print(f"   Users:     {num_users}")
    print(f"   Duration:  {duration_seconds}s")
    print(f"   Started:   {time.strftime('%Y-%m-%d %H:%M:%S')}")

    stats = LoadTestStats()
    stats.start_time = time.time()

    with ThreadPoolExecutor(max_workers=min(num_users, 50)) as executor:
        futures = []
        user_counter = 0
        end_time = time.time() + duration_seconds

        while time.time() < end_time:
            remaining = end_time - time.time()
            if remaining <= 0:
                break

            # Submit user simulations
            batch_size = min(num_users, int(remaining * 2))
            for _ in range(batch_size):
                user_counter += 1
                futures.append(executor.submit(simulate_user, base_url, user_counter, stats))

            # Wait a bit before next batch
            time.sleep(1)

        # Wait for remaining futures
        for future in as_completed(futures, timeout=30):
            try:
                future.result()
            except Exception as e:
                print(f"   ⚠️  Task failed: {e}")

    stats.end_time = time.time()
    stats.report()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Smart Commerce Platform Load Test")
    parser.add_argument("--base-url", default=BASE_URL, help="Base URL of the API Gateway")
    parser.add_argument("--users", type=int, default=10, help="Number of concurrent users")
    parser.add_argument("--duration", type=int, default=30, help="Test duration in seconds")
    args = parser.parse_args()

    BASE_URL = args.base_url
    run_load_test(args.base_url, args.users, args.duration)
