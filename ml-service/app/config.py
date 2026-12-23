"""Settings for the ML service, read from environment variables (or ml-service/.env)."""
from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

ML_ROOT = Path(__file__).resolve().parent.parent


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    # Shared secret the Spring Boot backend sends in X-Service-Key. Empty disables the check (dev only).
    ml_service_api_key: str = ""

    # Read-only access to the catalogue (books, authors, genres). Use a SELECT-only MySQL user in production.
    db_host: str = "localhost"
    db_port: int = 3306
    db_name: str = "purr_prose"
    db_username: str = "purr"
    db_password: str = ""

    artifacts_dir: Path = ML_ROOT / "artifacts"  # coread_neighbours.csv, level_thresholds.json
    texts_dir: Path = ML_ROOT / "data" / "texts"  # public-domain full texts, <open library work id>.txt
    gutenberg_matches: Path = ML_ROOT / "data" / "gutenberg_matches.csv"

    # Hybrid weights (spec defaults). Offline evaluation favours roughly 0.30 / 0.00 / 0.60 / 0.10 —
    # see docs/EVALUATION.md before changing them.
    weight_content: float = 0.30
    weight_preference: float = 0.25
    weight_history: float = 0.35
    weight_level: float = 0.10


@lru_cache
def get_settings() -> Settings:
    return Settings()
