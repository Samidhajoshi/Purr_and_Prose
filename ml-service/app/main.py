"""
Purr & Prose ML service (FastAPI). Only the Spring Boot backend calls it; it is never exposed to browsers.

  GET  /health                 liveness + model versions (public)
  POST /recommend              hybrid ranking with per-signal scores and explanations
  POST /similar                books like a given book
  POST /explain                why one particular book would (or would not) suit the user
  POST /classify               reading level of one book from its best available text
  POST /index/rebuild          reload the catalogue from MySQL and rebuild every index

The backend sends the user's preferences and library with each request, so this service holds no user data.
"""
from __future__ import annotations

import hmac
import logging
from contextlib import asynccontextmanager
from functools import lru_cache
from typing import Literal

from fastapi import Depends, FastAPI, Header, HTTPException, status
from pydantic import BaseModel, ConfigDict, Field
from pydantic.alias_generators import to_camel

from app.config import Settings, get_settings
from app.domain import Interaction, UserProfile
from app.engine import Engine, EngineHolder, mysql_engine_factory
from app.recommender import Recommendation

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger(__name__)


@asynccontextmanager
async def lifespan(_app: FastAPI):
    if not get_settings().ml_service_api_key:
        # Fine on 127.0.0.1 for local development; never expose the service like this.
        log.warning("ML_SERVICE_API_KEY is not set: the /internal endpoints accept calls without a key. "
                    "Set the same key here and in the backend before binding to anything but localhost.")
    yield


app = FastAPI(title="Purr & Prose ML service", version="0.3.0", lifespan=lifespan)

Level = Literal["BEGINNER", "MEDIUM", "ADVANCED"]
Status = Literal["WANT_TO_READ", "CURRENTLY_READING", "READ", "DROPPED"]


class CamelModel(BaseModel):
    model_config = ConfigDict(alias_generator=to_camel, populate_by_name=True)


# ------------------------------------------------------------------------------------------------ dependencies


@lru_cache
def get_engine_holder() -> EngineHolder:
    return EngineHolder(mysql_engine_factory(get_settings()))


def get_engine(holder: EngineHolder = Depends(get_engine_holder)) -> Engine:
    try:
        return holder.get()
    except Exception as e:  # database down or empty catalogue: say so instead of a bare 500
        logging.getLogger(__name__).exception("Engine could not be built")
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, f"Engine unavailable: {type(e).__name__}") from e


def require_service_key(
    x_service_key: str | None = Header(default=None),
    settings: Settings = Depends(get_settings),
) -> None:
    """Reject calls that do not carry the shared backend key (constant-time comparison)."""
    expected = settings.ml_service_api_key
    if expected and not hmac.compare_digest(x_service_key or "", expected):
        raise HTTPException(status_code=status.HTTP_401_UNAUTHORIZED, detail="Invalid service key")


# ------------------------------------------------------------------------------------------------ schemas


class InteractionIn(CamelModel):
    book_id: int
    status: Status
    rating: int | None = Field(default=None, ge=1, le=5)


class UserIn(CamelModel):
    reading_level: Level | None = None
    favourite_genres: list[str] = []  # genre slugs
    favourite_authors: list[str] = []  # normalised author names
    preferred_length: Literal["SHORT", "MEDIUM", "LONG", "ANY"] | None = None
    interactions: list[InteractionIn] = []

    def to_profile(self) -> UserProfile:
        return UserProfile(
            reading_level=self.reading_level,
            favourite_genres=frozenset(self.favourite_genres),
            favourite_authors=frozenset(self.favourite_authors),
            preferred_length=None if self.preferred_length in (None, "ANY") else self.preferred_length,
            interactions=[Interaction(i.book_id, i.status, i.rating) for i in self.interactions],
        )


class RecommendRequest(CamelModel):
    user: UserIn
    limit: int = Field(default=20, ge=1, le=100)
    include_read: bool = False
    strict_level: bool = False
    exclude_book_ids: list[int] = []


class SimilarRequest(CamelModel):
    book_id: int
    limit: int = Field(default=10, ge=1, le=50)
    exclude_book_ids: list[int] = []


class ExplainRequest(CamelModel):
    user: UserIn
    book_id: int


class ClassifyRequest(CamelModel):
    book_id: int


class ReasonOut(CamelModel):
    signal: str
    text: str
    evidence_book_id: int | None = None


class RecommendationOut(CamelModel):
    book_id: int
    score: float
    signals: dict[str, float]
    reasons: list[ReasonOut]

    @classmethod
    def of(cls, r: Recommendation) -> "RecommendationOut":
        return cls(book_id=r.book_id, score=round(r.score, 4), signals=r.signals,
                   reasons=[ReasonOut(signal=x.signal, text=x.text, evidence_book_id=x.evidence_book_id) for x in r.reasons])


class RecommendResponse(CamelModel):
    items: list[RecommendationOut]
    weights: dict[str, float]


class ClassifyResponse(CamelModel):
    book_id: int
    level: Level
    confidence: float
    method: str
    model_version: str
    text_source: str
    sample_word_count: int
    flesch_reading_ease: float
    features: dict
    notes: list[str]


# ------------------------------------------------------------------------------------------------ routes


@app.get("/health")
def health(settings: Settings = Depends(get_settings), holder: EngineHolder = Depends(get_engine_holder)) -> dict:
    engine = holder.current  # a health check never triggers a build
    return {"status": "UP", "engineLoaded": engine is not None,
            "books": len(engine.books) if engine else None,
            "classifierVersion": engine.classifier.model_version if engine else None}


@app.get("/internal/ping", dependencies=[Depends(require_service_key)])
def ping() -> dict:
    """Lets the backend confirm at startup that its key is accepted."""
    return {"ok": True}


@app.post("/recommend", response_model=RecommendResponse, response_model_by_alias=True,
          dependencies=[Depends(require_service_key)])
def recommend(req: RecommendRequest, engine: Engine = Depends(get_engine)) -> RecommendResponse:
    rec = engine.recommender.with_settings(exclude_read=not req.include_read, strict_level=req.strict_level)
    items = rec.recommend(req.user.to_profile(), n=req.limit, exclude=req.exclude_book_ids)
    return RecommendResponse(items=[RecommendationOut.of(r) for r in items], weights=rec.weights.as_dict())


@app.post("/similar", response_model=list[RecommendationOut], response_model_by_alias=True,
          dependencies=[Depends(require_service_key)])
def similar(req: SimilarRequest, engine: Engine = Depends(get_engine)) -> list[RecommendationOut]:
    if req.book_id not in engine.books:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Unknown book")
    return [RecommendationOut.of(r) for r in engine.recommender.similar(req.book_id, req.limit, req.exclude_book_ids)]


@app.post("/explain", response_model=RecommendationOut, response_model_by_alias=True,
          dependencies=[Depends(require_service_key)])
def explain(req: ExplainRequest, engine: Engine = Depends(get_engine)) -> RecommendationOut:
    r = engine.recommender.explain(req.user.to_profile(), req.book_id)
    if r is None:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Unknown book")
    return RecommendationOut.of(r)


@app.post("/classify", response_model=ClassifyResponse, response_model_by_alias=True,
          dependencies=[Depends(require_service_key)])
def classify(req: ClassifyRequest, engine: Engine = Depends(get_engine)) -> ClassifyResponse:
    if req.book_id not in engine.books:
        raise HTTPException(status.HTTP_404_NOT_FOUND, "Unknown book")
    p = engine.classify(req.book_id)
    if p is None:
        raise HTTPException(status.HTTP_422_UNPROCESSABLE_CONTENT, "No usable text for this book")
    return ClassifyResponse(book_id=req.book_id, level=p.level, confidence=p.confidence, method=p.method,
                            model_version=p.model_version, text_source=p.text_source,
                            sample_word_count=p.sample_word_count, flesch_reading_ease=p.flesch_reading_ease,
                            features=p.features, notes=p.notes)


@app.post("/index/rebuild", dependencies=[Depends(require_service_key)])
def rebuild(holder: EngineHolder = Depends(get_engine_holder)) -> dict:
    try:
        engine = holder.rebuild()
    except Exception as e:
        raise HTTPException(status.HTTP_503_SERVICE_UNAVAILABLE, f"Rebuild failed: {type(e).__name__}") from e
    return {"books": len(engine.books), "classifierVersion": engine.classifier.model_version}

