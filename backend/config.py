import os


class Settings:
    APP_VERSION: str = "1.0.0"
    GEMINI_API_KEY: str = os.getenv("GEMINI_API_KEY", "").strip()
    DEFAULT_MODEL: str = os.getenv("GEMINI_MODEL", "gemini-2.0-flash").strip()
    BACKEND_AUTH_TOKEN: str = os.getenv("BACKEND_AUTH_TOKEN", "").strip()
    DAILY_REQUEST_LIMIT: int = int(os.getenv("DAILY_REQUEST_LIMIT", "500"))
    SUPPORTED_MODELS = ["gemini-2.0-flash", "gemini-2.5-flash", "gemini-1.5-flash"]


settings = Settings()
