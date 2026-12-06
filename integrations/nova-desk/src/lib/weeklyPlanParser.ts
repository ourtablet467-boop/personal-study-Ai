import type { DayOfWeekKey, StudySubject, StudyTopic } from './models';

export interface ParsedSubjectDraft {
  key: string;
  name: string;
  colorIndex: number;
  alreadyExists: boolean;
  existingSubjectId: string | null;
  included: boolean;
}

export interface ParsedTopicDraft {
  id: string;
  subjectName: string;
  existingSubjectId: string | null;
  chapterTitle: string;
  topicTitle: string;
  dayOfWeek: DayOfWeekKey;
  estimatedMinutes: number;
  isUncertain: boolean;
  uncertaintyReason: string;
  isDuplicate: boolean;
  included: boolean;
}

export interface ParsedPlanBatch {
  subjects: ParsedSubjectDraft[];
  topics: ParsedTopicDraft[];
}

const BULLET_REGEX = /^\s*(?:[-*•▪◦‣–—]+|\[[ xX✓✗]?\]|[☐☑✓]|(?:\d+|[০-৯]+)[.)]|[a-zA-Z][)])\s+/;
const MARKDOWN_HEADING_REGEX = /^\s*#{1,4}\s+(.+?)\s*$/;
const BOLD_ONLY_REGEX = /^\s*\*\*(.+?)\*\*\s*:?\s*$/;
const SUBJECT_PREFIX_REGEX = /^(?:subject|sub|বিষয়|বিষয়)\s*[:\-–]\s*(.+)$/i;
const CHAPTER_PREFIX_REGEX = /^(?:chapter|chap|ch|unit|module|অধ্যায়|অধ্যায়)\s*[:.\-–]?\s*(.+)$/i;

const DURATION_HOUR_REGEX =
  /(?:^|\s|\()(\d+(?:\.\d+)?)\s*(?:hr|hrs|hour|hours|h|ঘণ্টা|ঘন্টা)(?:\s|\)|$|,|;)/i;
const DURATION_MINUTE_REGEX =
  /(?:^|\s|\()(\d+)\s*(?:min|mins|minute|minutes|m|মি\.?|মিনিট)(?:\s|\)|$|,|;)/i;

const BANGLA_DIGITS: Record<string, string> = {
  '০': '0',
  '১': '1',
  '২': '2',
  '৩': '3',
  '৪': '4',
  '৫': '5',
  '৬': '6',
  '৭': '7',
  '৮': '8',
  '৯': '9'
};

const DAY_TOKENS: Array<[RegExp, DayOfWeekKey]> = [
  [/\b(?:mon|monday)\b|সোমবার|সোম/i, 'MON'],
  [/\b(?:tue|tues|tuesday)\b|মঙ্গলবার|মঙ্গল/i, 'TUE'],
  [/\b(?:wed|wednesday)\b|বুধবার|বুধ/i, 'WED'],
  [/\b(?:thu|thur|thurs|thursday)\b|বৃহস্পতিবার|বৃহঃ|বৃহস্পতি/i, 'THU'],
  [/\b(?:fri|friday)\b|শুক্রবার|শুক্র/i, 'FRI'],
  [/\b(?:sat|saturday)\b|শনিবার|শনি/i, 'SAT'],
  [/\b(?:sun|sunday)\b|রবিবার|রবি/i, 'SUN']
];

function normalizeKey(raw: string): string {
  return raw.trim().toLowerCase().replace(/\s+/g, ' ');
}

function topicDuplicateKey(subjectName: string, topicTitle: string, day: DayOfWeekKey): string {
  return `${normalizeKey(subjectName)}|${normalizeKey(topicTitle)}|${day}`;
}

function convertBanglaDigits(input: string): string {
  return [...input].map((ch) => BANGLA_DIGITS[ch] ?? ch).join('');
}

function detectDay(text: string): DayOfWeekKey | null {
  for (const [regex, day] of DAY_TOKENS) {
    if (regex.test(text)) return day;
  }
  return null;
}

function isPureDayHeader(text: string): boolean {
  const words = text.trim().split(/\s+/).filter(Boolean);
  return (
    words.length <= 2 &&
    words.every(
      (token) =>
        DAY_TOKENS.some(([regex]) => regex.test(token)) ||
        token.toLowerCase() === 'day' ||
        token.toLowerCase() === 'plan'
    )
  );
}

function extractMinutes(rawLine: string): number | null {
  const ascii = convertBanglaDigits(rawLine);
  const hourMatch = DURATION_HOUR_REGEX.exec(ascii);
  if (hourMatch) {
    const hrs = Number(hourMatch[1]);
    if (!Number.isNaN(hrs) && hrs > 0) {
      return Math.min(480, Math.max(5, Math.floor(hrs * 60)));
    }
  }
  const minMatch = DURATION_MINUTE_REGEX.exec(ascii);
  if (minMatch) {
    const mins = Number(minMatch[1]);
    if (!Number.isNaN(mins) && mins > 0) {
      return Math.min(480, Math.max(5, Math.floor(mins)));
    }
  }
  return null;
}

function stripDurationAndDayTokens(text: string, removeDay: boolean): string {
  let cleaned = text.replace(/([০-৯]+(?:\.[০-৯]+)?)\s*(মি\.?|মিনিট|ঘণ্টা|ঘন্টা)/g, (_, num, unit) => {
    return `${convertBanglaDigits(num)} ${unit}`;
  });
  if (removeDay) {
    for (const [regex] of DAY_TOKENS) {
      const src = regex.source;
      cleaned = cleaned.replace(new RegExp(`\\(\\s*(?:${src})\\s*\\)`, 'gi'), ' ');
      cleaned = cleaned.replace(new RegExp(`(?:^|[-–|,]\\s*)(?:${src})\\s*$`, 'gi'), ' ');
      cleaned = cleaned.replace(new RegExp(`^(?:${src})\\s*[:\\-–|]\\s*`, 'gi'), '');
    }
  }
  cleaned = cleaned
    .replace(
      /\(\s*\d+(?:\.\d+)?\s*(?:hr|hrs|hour|hours|h|min|mins|minute|minutes|m|মি\.?|মিনিট|ঘণ্টা|ঘন্টা)\s*\)/gi,
      ' '
    )
    .replace(
      /(?:[-–|,]\s*)?\b\d+(?:\.\d+)?\s*(?:hr|hrs|hour|hours|h|min|mins|minute|minutes|m|মি\.?|মিনিট|ঘণ্টা|ঘন্টা)\s*$/gi,
      ' '
    );
  return cleaned.replace(/\s+/g, ' ').trim().replace(/^[-|,\s]+|[-|,\s]+$/g, '');
}

function detectUncertainty(topicTitle: string): string {
  const trimmed = topicTitle.trim();
  if (trimmed.length <= 2) return 'Too short — please clarify';
  if (trimmed.includes('???') || trimmed.includes('...') || trimmed.toUpperCase() === 'TBD') {
    return 'Unclear placeholder text';
  }
  if (!/[a-zA-Z\u0980-\u09FF]/.test(trimmed)) return 'Contains no subject words';
  return '';
}

export function parseWeeklyPlanDraft(params: {
  rawText: string;
  existingSubjects: StudySubject[];
  existingTopics: StudyTopic[];
  defaultDay: DayOfWeekKey;
  defaultSubject?: StudySubject | null;
}): ParsedPlanBatch {
  const { rawText, existingSubjects, existingTopics, defaultDay, defaultSubject } = params;
  const normalized = rawText.replace(/\r\n/g, '\n').replace(/\r/g, '\n').replace(/\u00a0/g, ' ');
  const nonEmptyLines = normalized
    .split('\n')
    .map((l) => l.trim())
    .filter(Boolean);

  const existingSubjectMap = new Map<string, StudySubject>();
  for (const s of existingSubjects) {
    existingSubjectMap.set(normalizeKey(s.name), s);
  }

  const existingTopicKeys = new Set<string>();
  for (const t of existingTopics) {
    const subName = existingSubjects.find((s) => s.id === t.subjectId)?.name ?? '';
    existingTopicKeys.add(topicDuplicateKey(subName, t.topicTitle, t.dayOfWeek));
  }

  const initialFallbackSubject = defaultSubject?.name || existingSubjects[0]?.name || 'General Study';
  let currentSubjectName = initialFallbackSubject;
  let currentChapter = '';
  let currentSectionDay: DayOfWeekKey | null = null;

  const discoveredSubjects = new Map<string, ParsedSubjectDraft>();
  const parsedTopics: ParsedTopicDraft[] = [];
  const seenBatchTopicKeys = new Set<string>();

  function ensureSubjectTracked(name: string): string {
    const clean = name.trim().slice(0, 80) || initialFallbackSubject;
    const norm = normalizeKey(clean);
    if (!discoveredSubjects.has(norm)) {
      const existing = existingSubjectMap.get(norm);
      discoveredSubjects.set(norm, {
        key: `${norm}_${discoveredSubjects.size}`,
        name: existing ? existing.name : clean,
        colorIndex: existing ? existing.colorIndex : discoveredSubjects.size % 6,
        alreadyExists: Boolean(existing),
        existingSubjectId: existing?.id ?? null,
        included: true
      });
    }
    return discoveredSubjects.get(norm)!.name;
  }

  nonEmptyLines.forEach((rawLine, idx) => {
    const strippedCandidate = rawLine.replace(/[:-]+$/, '').trim();
    const headerDayOnly = detectDay(strippedCandidate);
    if (headerDayOnly && isPureDayHeader(strippedCandidate)) {
      currentSectionDay = headerDayOnly;
      return;
    }

    const subPrefix = SUBJECT_PREFIX_REGEX.exec(rawLine);
    if (subPrefix) {
      const subName = subPrefix[1].trim().slice(0, 80);
      if (subName) {
        currentSubjectName = ensureSubjectTracked(subName);
        currentChapter = '';
        return;
      }
    }

    const mdMatch = MARKDOWN_HEADING_REGEX.exec(rawLine) ?? BOLD_ONLY_REGEX.exec(rawLine);
    if (mdMatch) {
      const heading = mdMatch[1].trim();
      const headingDay = detectDay(heading);
      if (headingDay && isPureDayHeader(heading)) {
        currentSectionDay = headingDay;
      } else if (CHAPTER_PREFIX_REGEX.test(heading)) {
        currentChapter = heading.slice(0, 100);
      } else if (heading) {
        currentSubjectName = ensureSubjectTracked(heading);
        currentChapter = '';
      }
      return;
    }

    const isBullet = BULLET_REGEX.test(rawLine);
    if (!isBullet && rawLine.endsWith(':') && rawLine.length <= 80) {
      const header = rawLine.slice(0, -1).trim();
      if (header) {
        if (CHAPTER_PREFIX_REGEX.test(header)) {
          currentChapter = header.slice(0, 100);
        } else {
          currentSubjectName = ensureSubjectTracked(header);
          currentChapter = '';
        }
        return;
      }
    }

    const withoutBullet = rawLine.replace(BULLET_REGEX, '').trim();
    if (!withoutBullet) return;

    const detectedLineDay = detectDay(withoutBullet);
    const lineDay = detectedLineDay ?? currentSectionDay ?? defaultDay;
    const lineMinutes = extractMinutes(withoutBullet) ?? 30;
    let workingText = stripDurationAndDayTokens(withoutBullet, Boolean(detectedLineDay));

    let lineSubject = currentSubjectName;
    let lineChapter = currentChapter;

    const colonIdx = workingText.indexOf(':');
    if (colonIdx >= 2 && colonIdx <= 36 && colonIdx < workingText.length - 2) {
      const lhs = workingText.slice(0, colonIdx).trim();
      const rhs = workingText.slice(colonIdx + 1).trim();
      if (CHAPTER_PREFIX_REGEX.test(lhs)) {
        lineChapter = lhs.slice(0, 100);
        workingText = rhs;
      } else if (!lhs.toLowerCase().includes('http')) {
        lineSubject = ensureSubjectTracked(lhs);
        workingText = rhs;
      }
    } else {
      const dashSplit = /^([^-–|]{2,32})\s+[–—-]\s+(.+)$/.exec(workingText);
      if (dashSplit) {
        const lhs = dashSplit[1].trim();
        const rhs = dashSplit[2].trim();
        if (existingSubjectMap.has(normalizeKey(lhs)) || lhs.split(' ').length <= 2) {
          lineSubject = ensureSubjectTracked(lhs);
          workingText = rhs;
        }
      }
    }

    const finalSubjectName = ensureSubjectTracked(lineSubject);
    const cleanTopic = workingText.trim().slice(0, 120);
    if (!cleanTopic) return;

    const uncertaintyReason = detectUncertainty(cleanTopic);
    const dupKey = topicDuplicateKey(finalSubjectName, cleanTopic, lineDay);
    const isDuplicate = existingTopicKeys.has(dupKey) || seenBatchTopicKeys.has(dupKey);
    seenBatchTopicKeys.add(dupKey);

    const matchedExisting = existingSubjectMap.get(normalizeKey(finalSubjectName));
    parsedTopics.push({
      id: `draft_${idx}_${cleanTopic.length}`,
      subjectName: finalSubjectName,
      existingSubjectId: matchedExisting?.id ?? null,
      chapterTitle: lineChapter,
      topicTitle: cleanTopic,
      dayOfWeek: lineDay,
      estimatedMinutes: lineMinutes,
      isUncertain: Boolean(uncertaintyReason),
      uncertaintyReason,
      isDuplicate,
      included: !isDuplicate
    });
  });

  const usedSubjectNorms = new Set(parsedTopics.map((t) => normalizeKey(t.subjectName)));
  const finalSubjects = [...discoveredSubjects.values()].filter(
    (s) => usedSubjectNorms.size === 0 || usedSubjectNorms.has(normalizeKey(s.name))
  );

  return {
    subjects: finalSubjects,
    topics: parsedTopics
  };
}
