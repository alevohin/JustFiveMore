"""Generate offline Russian clips with Silero v5_cis_base, speaker ru_ekaterina, 24 kHz mono PCM."""
import hashlib
import re
from pathlib import Path
import sys
import torch
import numpy as np

OUT = Path(__file__).resolve().parents[1] / 'app/src/main/assets/voice'
OUT.mkdir(parents=True, exist_ok=True)
RATE = 24000
words = {}
for start, step, names in [
    (1, 1, "од+ин два три чет+ыре пять шесть семь в+осемь д+евять д+есять од+иннадцать двен+адцать трин+адцать чет+ырнадцать пятн+адцать шестн+адцать семн+адцать восемн+адцать девятн+адцать"),
    (20, 10, "дв+адцать тр+идцать с+орок пятьдес+ят шестьдес+ят с+емьдесят в+осемьдесят девян+осто"),
    (100, 100, "сто дв+ести тр+иста чет+ыреста пятьс+от шестьс+от семьс+от восемьс+от девятьс+от"),
]:
    for i, word in enumerate(names.split()):
        words[start+i*step] = word


def number(n, duration=False):
    parts = []
    if n >= 100:
        parts.append(words[n//100*100])
        n %= 100
    if n >= 20:
        parts.append(words[n//10*10])
        n %= 10
    if n:
        units = {1: 'одн+а', 2: 'две'} if duration else {}
        parts.append(units.get(n, words[n]))
    return ' '.join(parts)


def unit(n):
    if 11 <= n % 100 <= 14:
        return 'сек+унд'
    if n % 10 == 1:
        return 'сек+унда'
    return 'сек+унды' if n % 10 in (2, 3, 4) else 'сек+унд'


# Vary the whole sentence and emphasis. Each milestone has its own rotation.
sets = {
    'at30_': [
        'Тр+идцать! Зд+орово, дав+ай ещё!',
        'Тр+идцать сек+унд! У теб+я отл+ично получ+ается!',
        'Тр+идцать! Полмин+уты +есть, так держ+ать!',
        'Тр+идцать! Молод+ец! Продолж+ай!',
        'Тр+идцать! Да ты в хор+ошей ф+орме!',
        'Тр+идцать! В+от +это я поним+аю!',
    ],
    'at45_': [
        'С+орок пять! Как ты кл+ассно д+ержишься!',
        'С+орок пять! До мин+уты пятн+адцать сек+унд!',
        'С+орок пять! Дав+ай, дав+ай, ещё немн+ого!',
        'С+орок пять! Я за теб+я бол+ею!',
        'С+орок пять! Ух ты, к+акая в+ыдержка!',
        'С+орок пять! Уж+е три ч+етверти мин+уты!',
    ],
    'at60_': [
        'Шестьдес+ят! Ц+елая мин+ута! Бр+аво!',
        'Шестьдес+ят! Мин+ута есть! Дав+ай д+альше!',
        'Шестьдес+ят! Вот +это да! Поздравл+яю!',
        'Шестьдес+ят! Ц+елая мин+ута! Горж+усь тоб+ой!',
        'Шестьдес+ят! Мин+ута! Вот +это с+ила!',
        'Шестьдес+ят! Мин+ута позад+и, отл+ично!',
    ],
    'cheer_': [
        'Дав+ай, дав+ай! Ты м+ожешь!',
        'Вот +это в+ыдержка!',
        'Отл+ично! Так держ+ать!',
        'Ты мен+я удивл+яешь!',
        'Я с тоб+ой! Ещё немн+ого!',
        'Ну ты даёшь! Кр+уто!',
        'Продолж+ай, всё получ+ается!',
        'Ух ты! Вот +это в+ыдержка!',
        'К+ак же зд+орово!',
        'Молод+ец! Д+ержишься ув+еренно!',
        'У теб+я отл+ично идёт!',
        'Дав+ай ещё! Я за теб+я!',
    ],
    'record_': [
        'Ты поб+ил свой рек+орд! Поздравл+яю!',
        'Ух ты, н+овый рек+орд! Дав+ай, дав+ай!',
        'Да! Л+ичный рек+орд! Вот +это да!',
        'Ты превзошёл себ+я! Н+овый рек+орд!',
        'Рек+орд поб+ит! Бр+аво!',
        'Есть! Твой л+учший результ+ат! Поздравл+яю!',
    ],
    'finish_': [
        'Н+овый л+ичный рек+орд!',
        'Поздравл+яю! Рек+орд поб+ит!',
        'Да! +Это твой рек+орд!',
    ],
    'start_': ['Старт!', 'Вперёд!', 'Н+ачали!'],
}
clips = {key + str(i): phrase for key, phrases in sets.items() for i, phrase in enumerate(phrases)}
clips.update({str(n): number(n) + '!' for n in sorted(set(words) | set(range(5, 301, 5)))})
clips.update({
    'result': 'Твой результ+ат', 'save': 'Сохран+ить результ+ат?',
    'short': 'М+еньше сек+унды.',
    'one': 'одн+а', 'two': 'две', 'second': 'сек+унда.', 'few': 'сек+унды.',
    'many': 'сек+унд.', 'one_thousand': 'одн+а', 'thousand': 'т+ысяча',
    'thousands_few': 'т+ысячи', 'thousands': 'т+ысяч',
})
for n in range(1, 121):
    clips['time_'+str(n)] = f'Твой результ+ат, {number(n, True)} {unit(n)}!'


def render(key, phrase):
    # Explicit stress marks avoid the homograph сорок (число) / сорок (птиц).
    # This model also needs marks on single-vowel words inside longer numbers.
    def stress(match):
        word = match.group()
        vowels = re.findall('[аеёиоуыэюя]', word.lower())
        if len(vowels) == 1 and word.lower() not in ('в', 'на', 'до', 'за', 'и', 'у', 'не'):
            return re.sub('([аеёиоуыэюя])', r'+\1', word, flags=re.I)
        return word

    phrase = re.sub(r'[А-Яа-яЁё+]+', lambda m: m.group() if '+' in m.group() else stress(m), phrase)
    parts = []
    for line in re.split(r'(?<=[!?]) +', phrase):
        raw = model.apply_tts(text=line, speaker='ru_ekaterina', sample_rate=RATE).numpy()
        active = np.flatnonzero(np.abs(raw) > .009)
        if parts:
            parts.append(np.zeros(int(.17 * RATE)))
        parts.append(raw[max(0, active[0]-400):active[-1]+700])
    raw = np.concatenate(parts)
    active = np.flatnonzero(np.abs(raw) > .009)
    audio = raw[max(0, active[0]-550):active[-1]+1150]
    # Keep breaths but shorten long sentence breaks during a timed hold.
    voiced = np.flatnonzero(np.abs(audio) > .006)
    for i in np.flatnonzero(np.diff(voiced) > RATE * .30)[::-1]:
        audio = np.concatenate((audio[:voiced[i]+2400], audio[voiced[i+1]-2400:]))
    # Give encouragement a quicker upbeat attack and a softer landing.
    if key.startswith(('cheer_', 'at', 'record_', 'finish_', 'start_')):
        pace = np.interp(np.linspace(0, 1, len(audio)), [0, .13, .32, .55, .82, 1],
                         [1.035, 1.105, 1.02, 1.04, 1.085, .99])
        audio = np.interp(np.cumsum(pace), np.arange(len(audio)), audio, right=0)
    if key.isdigit() and int(key) <= 10 and len(audio) > RATE * .88:
        audio = np.interp(np.linspace(0, len(audio)-1, int(RATE*.88)), np.arange(len(audio)), audio)
    audio = np.tanh(audio * (1.55 / np.max(np.abs(audio))))
    audio[:120] *= np.linspace(0, 1, 120)
    audio[-240:] *= np.linspace(1, 0, 240)
    print(key, round(len(audio)/RATE, 3), phrase, flush=True)
    (OUT / (key + '.pcm')).write_bytes((audio*32500).astype('<i2').tobytes())


if __name__ == '__main__':
    torch.set_num_threads(4)
    torch.manual_seed(48)
    # Torch packages contain executable code. Accept only the reviewed model file.
    expected = 'ba41b18f6a707ad93605a162998865e7c087153d2e010a26dd02229dab0e672a'
    if len(sys.argv) < 2 or hashlib.sha256(Path(sys.argv[1]).read_bytes()).hexdigest() != expected:
        sys.exit("Pass the v5_cis_base.pt file described in CONTRIBUTING.md")
    model = torch.package.PackageImporter(sys.argv[1]).load_pickle('tts_models', 'model')
    for key, phrase in clips.items():
        if len(sys.argv) == 2 or key in sys.argv[2:]:
            render(key, phrase)
