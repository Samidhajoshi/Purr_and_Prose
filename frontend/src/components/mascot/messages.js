// Small talk for Purrcival. Keep each line short, warm and honest: no fake stats here.
export const GREETINGS = [
  'What adventure are we reading today?',
  'I saved you the comfiest chair by the window.',
  'The shelves have been whispering about you.',
  'A good book and a warm lap. What more could a cat want?',
  'I alphabetised the poetry section. Twice. Now, where were we?',
  'Every chapter is a little door. Shall we open one?',
]

export const pick = (list) => list[Math.floor(Math.random() * list.length)]

export function timeOfDayGreeting(date = new Date()) {
  const h = date.getHours()
  if (h < 5) return 'Up late with a good book'
  if (h < 12) return 'Good morning'
  if (h < 17) return 'Good afternoon'
  return 'Good evening'
}
