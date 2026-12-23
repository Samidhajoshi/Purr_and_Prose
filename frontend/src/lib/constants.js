import { BookmarkPlus, BookOpen, CheckCircle2, CircleSlash } from 'lucide-react'

export const STATUSES = {
  WANT_TO_READ: { label: 'Want to Read', short: 'Want to read', icon: BookmarkPlus, tint: 'bg-lilac', text: 'text-plum' },
  CURRENTLY_READING: { label: 'Currently Reading', short: 'Reading', icon: BookOpen, tint: 'bg-blush', text: 'text-plum' },
  READ: { label: 'Read', short: 'Read', icon: CheckCircle2, tint: 'bg-sage', text: 'text-plum' },
  DROPPED: { label: 'Dropped', short: 'Dropped', icon: CircleSlash, tint: 'bg-parchment', text: 'text-cocoa' },
}
export const STATUS_ORDER = ['WANT_TO_READ', 'CURRENTLY_READING', 'READ', 'DROPPED']

export const LEVELS = {
  BEGINNER: { label: 'Beginner', blurb: 'Light, flowing reads. Short sentences, familiar words.', dots: 1 },
  MEDIUM: { label: 'Medium', blurb: 'Comfortable with richer prose and longer chapters.', dots: 2 },
  ADVANCED: { label: 'Advanced', blurb: 'Dense, literary or technical writing is a treat.', dots: 3 },
}

export const LENGTHS = {
  SHORT: { label: 'Short', hint: 'under 250 pages' },
  MEDIUM: { label: 'Medium', hint: '250–450 pages' },
  LONG: { label: 'Long', hint: 'over 450 pages' },
  ANY: { label: 'Any length', hint: 'I am not fussy' },
}

export const SORTS = {
  RELEVANCE: 'Best match',
  POPULARITY: 'Most popular',
  RATING: 'Highest rated',
  NEWEST: 'Newest',
  TITLE: 'Title A–Z',
}
