FROM python:3.13-slim
WORKDIR /tests
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY tests ./tests
CMD ["pytest", "-v", "-s", "--durations=0", "--durations-min=0", "tests"]
